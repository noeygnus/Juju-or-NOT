#!/usr/bin/env bash
# 두 커밋 사이의 API·DB 변경을 Markdown 으로 요약해 stdout 에 출력한다. (변경이 없으면 아무것도 출력하지 않음)
#   - DB : Flyway 마이그레이션 파일 추가(DDL 요약) / 기존 파일 수정·삭제(경고)
#   - API: 두 커밋에서 각각 OpenAPI 스펙을 추출(./gradlew openApiSpec)해 oasdiff 로 비교
# 빌드 로그 등 진행 상황은 stderr 로 보낸다.
#
# 사용: backend/scripts/api-db-changes.sh <base-commit> <head-commit> > changes.md
# 필요: git, docker (스펙 추출의 Testcontainers + oasdiff 실행)
set -euo pipefail

if [ $# -ne 2 ]; then
    echo "usage: $0 <base-commit> <head-commit>" >&2
    exit 2
fi

ROOT=$(git rev-parse --show-toplevel)
BASE=$(git -C "$ROOT" rev-parse --verify "$1^{commit}")
HEAD=$(git -C "$ROOT" rev-parse --verify "$2^{commit}")

MIGRATION_DIR=backend/src/main/resources/db/migration
SPEC_EXPORT_TEST=backend/src/test/java/com/nhyh/joojoo/OpenApiSpecExportTest.java
OASDIFF_IMAGE=tufin/oasdiff:v1.32.1

WORK=$(mktemp -d)
cleanup() {
    for wt in "$WORK"/wt-*; do
        [ -d "$wt" ] && git -C "$ROOT" worktree remove --force "$wt" >/dev/null 2>&1 || true
    done
    rm -rf "$WORK"
}
trap cleanup EXIT

log() { echo "[api-db-changes] $*" >&2; }

# ── DB ────────────────────────────────────────────────────────────────────────

# 마이그레이션 SQL 을 문장 단위로 나눠 DDL 은 한 줄로 접어 보여주고, 데이터 변경(DML)은 대상 테이블만 모은다.
# CREATE TABLE 은 잘리면 컬럼이 안 보이므로 "컬럼명 타입" 을 한 줄씩 펼친다.
summarize_sql() {
    awk '
        # 괄호 깊이 0 의 쉼표로 컬럼 정의를 나눠 "  컬럼명 타입" 목록으로 만든다. (제약조건 절은 제외)
        function create_table(s,    open, name, body, depth, item, out, i, c, w) {
            open = index(s, "(")
            name = substr(s, 1, open - 1); sub(/ $/, "", name)
            body = substr(s, open + 1)
            sub(/\)[^)]*$/, "", body)
            out = name; depth = 0; item = ""
            for (i = 1; i <= length(body) + 1; i++) {
                c = (i <= length(body)) ? substr(body, i, 1) : ","
                if (c == "(") depth++
                if (c == ")") depth--
                if (c == "," && depth == 0) {
                    sub(/^ /, "", item)
                    split(item, w, " ")
                    if (toupper(w[1]) !~ /^(CONSTRAINT|PRIMARY|UNIQUE|FOREIGN|CHECK|EXCLUDE)$/)
                        out = out "\n  " w[1] " " w[2]
                    item = ""
                } else item = item c
            }
            return out
        }
        { sub(/--.*/, ""); buf = buf " " $0 }
        END {
            n = split(buf, stmts, ";")
            for (i = 1; i <= n; i++) {
                s = stmts[i]
                gsub(/[ \t\r\n]+/, " ", s); sub(/^ /, "", s); sub(/ $/, "", s)
                if (s == "") continue
                kw = toupper(s)
                if (kw ~ /^CREATE TABLE/ && index(s, "(") > 0) {
                    ddl[++d] = create_table(s)
                } else if (kw ~ /^(CREATE|ALTER|DROP|RENAME|TRUNCATE|COMMENT ON)/) {
                    if (length(s) > 160) s = substr(s, 1, 157) "..."
                    ddl[++d] = s
                } else if (match(kw, /^(INSERT INTO|UPDATE|DELETE FROM) [A-Z0-9_."]+/)) {
                    split(substr(s, 1, RLENGTH), w, " ")
                    target = w[length(w)]
                    op = (kw ~ /^INSERT/) ? "INSERT" : (kw ~ /^UPDATE/) ? "UPDATE" : "DELETE"
                    key = op " " target
                    if (!(key in seen)) { seen[key] = 1; dml[++m] = key }
                }
            }
            if (d > 0) {
                print "```sql"
                for (i = 1; i <= d; i++) print ddl[i]
                print "```"
            }
            if (m > 0) {
                line = "- 데이터 변경:"
                for (i = 1; i <= m; i++) line = line " `" dml[i] "`"
                print line
            }
        }
    '
}

db_section() {
    local changes
    changes=$(git -C "$ROOT" diff --name-status --no-renames "$BASE" "$HEAD" -- "$MIGRATION_DIR")
    [ -z "$changes" ] && return 0

    echo "## 🗄️ DB 변경 (Flyway)"
    echo
    while IFS=$'\t' read -r status path; do
        local file
        file=$(basename "$path")
        case "$status" in
            A)
                echo "#### ➕ \`$file\`"
                git -C "$ROOT" show "$HEAD:$path" | summarize_sql
                ;;
            M)
                echo "#### 🚨 \`$file\` 수정됨"
                echo "- 이미 적용된 마이그레이션은 수정하면 체크섬 불일치로 부팅이 실패합니다. 새 V 파일로 변경하세요."
                ;;
            D)
                echo "#### 🚨 \`$file\` 삭제됨"
                echo "- 이미 적용된 마이그레이션을 삭제하면 Flyway 검증이 실패합니다."
                ;;
        esac
        echo
    done <<< "$changes"
}

# ── API ───────────────────────────────────────────────────────────────────────

# 커밋을 임시 worktree 로 꺼내 스펙을 추출한다. 현재 작업 트리는 건드리지 않는다.
# (if 조건 안에서 호출되면 set -e 가 꺼지므로 단계마다 실패를 직접 전파한다)
export_spec() {
    local commit=$1 out=$2
    local wt="$WORK/wt-${commit:0:12}"
    git -C "$ROOT" worktree add --detach "$wt" "$commit" >/dev/null 2>&1 || return 1
    log "스펙 추출: ${commit:0:8}"
    (cd "$wt/backend" && bash ./gradlew openApiSpec --no-daemon -q) >&2 || return 1
    cp "$wt/backend/build/openapi.json" "$out" || return 1
}

# docker -v 에 넘길 호스트 경로. (Windows Git Bash 에서 로컬 실행할 때는 C:/... 형식이 필요)
host_path() {
    (cd "$1" && pwd -W 2>/dev/null) || (cd "$1" && pwd)
}

oasdiff() {
    MSYS_NO_PATHCONV=1 docker run --rm -v "$(host_path "$WORK/specs"):/specs" "$OASDIFF_IMAGE" "$@"
}

api_section() {
    # 마이그레이션만 바뀐 경우 등 API 에 영향이 없으면 부팅(스펙 추출)을 건너뛴다.
    if git -C "$ROOT" diff --quiet "$BASE" "$HEAD" -- backend/src/main backend/build.gradle \
            ":(exclude)$MIGRATION_DIR"; then
        log "API 관련 소스 변경 없음 → 스펙 비교 생략"
        return 0
    fi

    if ! git -C "$ROOT" cat-file -e "$BASE:$SPEC_EXPORT_TEST" 2>/dev/null; then
        log "기준 커밋에 스펙 추출 테스트가 없음 → 스펙 비교 생략"
        printf '## 🔌 API 변경\n\n- 기준 커밋(`%s`)에 스펙 추출 장치가 없어 비교를 건너뛰었습니다.\n\n' "${BASE:0:8}"
        return 0
    fi

    mkdir -p "$WORK/specs"
    if ! export_spec "$BASE" "$WORK/specs/base.json" || ! export_spec "$HEAD" "$WORK/specs/head.json"; then
        log "스펙 추출 실패"
        printf '## 🔌 API 변경\n\n- ⚠️ 스펙 추출(앱 부팅)에 실패해 비교하지 못했습니다. 빌드 로그를 확인하세요.\n\n'
        return 0
    fi

    local changelog
    changelog=$(oasdiff changelog /specs/base.json /specs/head.json -f markdown \
        | sed '/^# API Changelog/d; /^## API Changes/d' \
        | cat -s | sed '/./,$!d')
    [ -z "$changelog" ] && return 0

    echo "## 🔌 API 변경"
    echo
    if ! oasdiff breaking /specs/base.json /specs/head.json --fail-on ERR >/dev/null; then
        echo "> 🚨 **호환이 깨지는 변경이 포함되어 있습니다.** (기존 프론트 코드가 동작하지 않을 수 있음)"
        echo
    fi
    echo "$changelog"
    echo
}

db_section
api_section

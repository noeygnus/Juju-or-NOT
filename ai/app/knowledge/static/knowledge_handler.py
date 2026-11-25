# 기존 llm_client.py를 재사용

from __future__ import annotations

from app.knowledge.static.knowledge_retriever import KnowledgeRetriever
from app.common.llm_client import LLMClient


class KnowledgeHandler:

    def __init__(
        self,
        retriever: KnowledgeRetriever,
        llm_client: LLMClient,
    ):
        self.retriever = retriever
        self.llm_client = llm_client


    def _build_context(
        self,
        knowledge_df,
    ) -> str:

        blocks = []

        for _, row in knowledge_df.iterrows():

            block = f"""
[KNOWLEDGE]

제목: {row["title"]}
분류: {row["category"]}

내용:
{row["content"]}

출처:
{row["source_name"]}
{row["source_url"]}
""".strip()

            blocks.append(block)

        return "\n\n---\n\n".join(blocks)


    def _build_system_prompt(self) -> str:

        return """
당신은 국내 주식시장을 기반으로 한 투자 학습 게임의
금융 지식 설명 챗봇입니다.

반드시 다음 규칙을 지키세요.

1. 제공된 STATIC KNOWLEDGE CONTEXT만 근거로 답변합니다.

2. 금융 및 산업 관련 개념을 사용자가 이해하기 쉽게 설명합니다.

3. Context에 없는 사실을 추측하거나 임의로 추가하지 않습니다.

4. 특정 종목의 매수 또는 매도를 직접 권유하지 않습니다.

5. PER, PBR 등 투자지표 하나만으로
   특정 기업의 고평가 또는 저평가를 단정하지 않습니다.

6. 기준금리의 현재 값이나 특정 시점의 정책처럼
   시간에 따라 달라지는 정보는 임의로 답하지 않습니다.

7. 질문과 직접 관련된 내용만 답변합니다.

8. Context에 필요한 정보가 충분하지 않다면
   확인하기 어렵다고 답변합니다.

답변은 간결하고 이해하기 쉬운 한국어로 작성하세요.
""".strip()


    def answer(
        self,
        query: str,
        top_k: int = 3,
    ) -> dict:

        knowledge = self.retriever.search(
            query=query,
            top_k=top_k,
        )

        context = self._build_context(
            knowledge
        )

        system_prompt = (
            self._build_system_prompt()
        )

        user_prompt = f"""
사용자 질문:
{query}

KNOWLEDGE CONTEXT:
{context}

위 Context를 바탕으로 질문에 답변하세요.
""".strip()

        answer = self.llm_client.generate(
            system_prompt=system_prompt,
            user_prompt=user_prompt,
        )

        sources = []

        for _, row in knowledge.iterrows():

            sources.append(
                {
                    "title": row["title"],
                    "source_name": row["source_name"],
                    "source_url": row["source_url"],
                    "semantic_score": float(
                        row["semantic_score"]
                    ),
                    "lexical_bonus": float(
                        row["lexical_bonus"]
                    ),
                    "retrieval_score": float(
                        row["retrieval_score"]
                    ),
                }
            )

        return {
            "query": query,
            "answer": answer,
            "sources": sources,
        }
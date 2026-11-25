import type { KeyboardEvent } from "react";
import { SearchIcon } from "./SearchIcon";
import "./SearchInput.css";

interface SearchInputProps {
    value: string;
    onChange: (value: string) => void;
    placeholder?: string;
    ariaLabel: string;
    onKeyDown?: (event: KeyboardEvent<HTMLInputElement>) => void;
    className?: string;
}

/** 사이트 전체 검색창 공용 컴포넌트. 돋보기 아이콘 + input. */
export function SearchInput({ value, onChange, placeholder, ariaLabel, onKeyDown, className }: SearchInputProps) {
    return (
        <div className={`search-input${className ? ` ${className}` : ""}`}>
            <SearchIcon className="search-input__icon" />
            <input
                type="search"
                className="search-input__field"
                placeholder={placeholder}
                value={value}
                onChange={(event) => onChange(event.target.value)}
                onKeyDown={onKeyDown}
                aria-label={ariaLabel}
            />
        </div>
    );
}

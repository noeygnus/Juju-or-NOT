interface SearchIconProps {
    className?: string;
}

/** Lucide "search" 아이콘(MIT). 별도 패키지 설치 없이 SVG만 가져와 재사용한다. */
export function SearchIcon({ className }: SearchIconProps) {
    return (
        <svg
            className={className}
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth={2}
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
        >
            <circle cx="11" cy="11" r="8" />
            <path d="m21 21-4.3-4.3" />
        </svg>
    );
}

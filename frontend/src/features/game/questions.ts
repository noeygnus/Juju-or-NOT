export interface Question {
    question: string;
    choices: [string, string, string];
    answer: number;
    explanation: string;
}


export type QuizCategory = 'economy' | 'entertainment';

const ECONOMY_QUESTIONS: Question[] = [
    {
        question: '인플레이션이 발생했다는 의미로 가장 적절한 것은?',
        choices: ['물가가 전반적으로 지속해서 상승한다.', '모든 주식 가격이 하락한다.', '은행의 예금이 사라진다.'],
        answer: 0,
        explanation: '인플레이션은 여러 상품과 서비스의 가격이 전반적으로 계속 오르는 현상입니다.'
    },
    {
        question: '주식을 산다는 것은 일반적으로 무엇을 의미할까?',
        choices: ['기업에 돈을 빌려준다.', '은행에 정기예금을 가입한다.', '기업의 지분 일부를 보유한다.'],
        answer: 2,
        explanation: '주식은 회사의 지분입니다. 주식을 사면 그 회사의 일부를 가진 주주가 됩니다.'
    },
    {
        question: 'ETF에 대한 설명으로 가장 적절한 것은?',
        choices: ['정해진 기간 동안 은행에 돈을 맡기는 상품이다.', '국가에서만 발행할 수 있는 화폐이다.', '여러 자산으로 구성될 수 있고 거래소에서 사고팔 수 있는 상품이다.'],
        answer: 2,
        explanation: 'ETF는 여러 자산을 담을 수 있고 주식처럼 거래소에서 사고팔 수 있는 상품입니다.'
    },
    {
        question: '일반적으로 기준금리가 오르면 대출 이자 부담은 어떻게 될 가능성이 높을까?',
        choices: ['반드시 0원이 된다.', '증가할 가능성이 높다.', '항상 절반으로 줄어든다.'],
        answer: 1,
        explanation: '기준금리가 오르면 대출 금리도 오를 가능성이 커져 이자 부담이 늘 수 있습니다.'
    },
    {
        question: '시가총액을 계산하는 기본적인 방법은?',
        choices: ['주가 ÷ 발행주식 수', '주가 × 발행주식 수', '매출액 × 환율'],
        answer: 1,
        explanation: '시가총액은 현재 주가에 발행주식 수를 곱해 계산합니다.'
    }
];


const ENTERTAINMENT_QUESTIONS: Question[] = [
    { question: '가위바위보에서 가위를 이기는 것은?', choices: ['보', '바위', '가위'], answer: 1,
      explanation: '바위는 가위를 이기고, 가위는 보를 이기며, 보는 바위를 이깁니다.' },
    { question: '테트리스의 기본 블록 하나는 몇 개의 정사각형으로 이루어질까?', choices: ['3개', '5개', '4개'], answer: 2,
      explanation: '테트리스의 기본 블록은 정사각형 네 개를 이어 붙인 모양입니다.' },
    { question: '동화 신데렐라에서 마법이 풀리는 시각은?', choices: ['밤 12시', '오후 6시', '아침 9시'], answer: 0,
      explanation: '신데렐라는 마법이 풀리는 자정, 즉 밤 12시 전에 돌아와야 합니다.' },
    { question: '음악에서 도·레·미 다음에 오는 음은?', choices: ['솔', '라', '파'], answer: 2,
      explanation: '음계는 도, 레, 미, 파, 솔, 라, 시 순서로 이어집니다.' },
    { question: '체스에서 L자 모양으로 이동하는 기물은?', choices: ['룩', '나이트', '비숍'], answer: 1,
      explanation: '나이트는 한 방향으로 두 칸, 직각 방향으로 한 칸 이동하며 다른 기물을 뛰어넘을 수 있습니다.' }
];

export const QUIZ_CATEGORIES = {
    economy: { label: '경제 퀴즈', noteCategory: '경제/금융', questions: ECONOMY_QUESTIONS },
    entertainment: { label: '오락 퀴즈', noteCategory: '오락', questions: ENTERTAINMENT_QUESTIONS }
} satisfies Record<QuizCategory, { label: string; noteCategory: string; questions: Question[] }>;

from app.chatbot.unified_chatbot import UnifiedChatbot

from app.common.llm_client import LLMClient
from app.common.stock_mapper import StockMapper

from app.router.query_router import QueryRouter
from app.router.knowledge_router import KnowledgeRouter

from app.news.news_handler import NewsHandler

from app.knowledge.static.knowledge_handler import (
    KnowledgeHandler,
)

from app.knowledge.static.knowledge_retriever import (
    KnowledgeRetriever,
)

from app.knowledge.temporal.temporal_knowledge_handler import (
    TemporalKnowledgeHandler,
)

from app.knowledge.temporal.temporal_knowledge_retriever import (
    TemporalKnowledgeRetriever,
)

from app.game_data.game_data_handler import (
    GameDataHandler,
)



def create_chatbot():

    # =====================
    # Common
    # =====================

    llm_client = LLMClient()

    stock_mapper = StockMapper()


    # =====================
    # Router
    # =====================

    query_router = QueryRouter(
        llm_client=llm_client
    )

    knowledge_router = KnowledgeRouter()


    # =====================
    # NEWS
    # =====================

    news_handler = NewsHandler(
        stock_mapper=stock_mapper
    )


    # =====================
    # STATIC KNOWLEDGE
    # =====================

    knowledge_retriever = KnowledgeRetriever()

    knowledge_handler = KnowledgeHandler(
        retriever=knowledge_retriever,
        llm_client=llm_client,
    )


    # =====================
    # TEMPORAL KNOWLEDGE
    # =====================

    temporal_retriever = (
        TemporalKnowledgeRetriever()
    )

    temporal_handler = TemporalKnowledgeHandler(
        retriever=temporal_retriever,
        llm_client=llm_client,
    )


    # =====================
    # GAME DATA
    # =====================

    game_data_handler = GameDataHandler()


    # =====================
    # Unified Chatbot
    # =====================

    chatbot = UnifiedChatbot(

        news_handler=news_handler,

        knowledge_handler=knowledge_handler,

        temporal_knowledge_handler=temporal_handler,

        game_data_handler=game_data_handler,

        knowledge_router=knowledge_router,

        stock_mapper=stock_mapper,

        query_router=query_router,
    )


    return chatbot
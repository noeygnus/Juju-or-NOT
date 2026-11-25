from fastapi import FastAPI

from app.api import chat_router
from app.chatbot_factory import create_chatbot


app = FastAPI(
    title="Stock AI Chatbot"
)


chatbot = create_chatbot()


chat_router.set_chatbot(
    chatbot
)


app.include_router(
    chat_router.router
)


@app.get("/health")
def health():

    return {
        "status":"ok"
    }
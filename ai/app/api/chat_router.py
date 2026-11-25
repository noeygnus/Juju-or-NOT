from fastapi import APIRouter
from pydantic import BaseModel


router = APIRouter(
    prefix="/chat",
    tags=["chat"]
)


chatbot = None


def set_chatbot(instance):

    global chatbot

    chatbot = instance



class ChatRequest(BaseModel):

    query: str

    game_date: str

    market_status: str = "CLOSED"



@router.post("")
def chat(
    request: ChatRequest
):

    result = chatbot.ask(

        query=request.query,

        game_date=request.game_date,

        market_status=request.market_status,

    )


    return result
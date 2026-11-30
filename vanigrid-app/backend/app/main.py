"""VaniGrid FastAPI application entry point."""

from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse

from app.api.routes import router
from app.core.config import get_settings
from app.database.session import init_db

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s [%(name)s] %(message)s",
)
logger = logging.getLogger("vanigrid")


@asynccontextmanager
async def lifespan(_app: FastAPI):
    settings = get_settings()
    init_db()
    logger.info(
        "VaniGrid API starting in %s mode (no external speech API credentials required).",
        settings.app_env,
    )
    yield


def create_app() -> FastAPI:
    settings = get_settings()
    application = FastAPI(
        title=settings.app_name,
        version=settings.app_version,
        description=(
            "Voice-first Wear OS smartwatch backend receiving recognized transcripts "
            "from Android SpeechRecognizer for intent processing and SQLite persistence."
        ),
        lifespan=lifespan,
    )

    @application.exception_handler(Exception)
    async def unhandled_exception_handler(_request: Request, exc: Exception) -> JSONResponse:
        logger.error("Unhandled backend exception: %s", exc.__class__.__name__)
        return JSONResponse(
            status_code=500,
            content={"detail": "An internal error occurred while processing your request."},
        )

    application.include_router(router)
    return application


app = create_app()

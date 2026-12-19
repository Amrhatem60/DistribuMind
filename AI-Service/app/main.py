from fastapi import FastAPI, Request, HTTPException
import logging
import time
import uuid
from contextlib import asynccontextmanager
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from fastapi import Depends
from app.security import require_internal_service_token
from app.config import configured_value, settings
from app.routers.demand import router as demand_router
from app.routers.kpi import router as kpi_router
from app.routers.scenario import router as scenario_router
from app.routers.assistant import router as assistant_router
from app.routers.forecast import router as forecast_router
from app.services.claude_client import claude_client


logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s | %(levelname)s | %(name)s | %(message)s",
)

logger = logging.getLogger("distribumind.ai")


@asynccontextmanager
async def lifespan(app: FastAPI):
    logger.info("DistribuMind AI Service starting.")
    yield
    await claude_client.close()
    logger.info("DistribuMind AI Service stopped.")


app = FastAPI(
    title="DistribuMind AI Service",
    description=(
        "Internal AI service for business explanations, "
        "KPI summaries, and demand insights."
    ),
    version=settings.app_version,
    lifespan=lifespan,
    telemetry={"tracing": False, "metrics": False, "logs": False, "operation_spans": False, "auto_configure": False},
)


@app.middleware("http")
async def request_logging_middleware(
    request: Request,
    call_next,
):
    request_id = str(uuid.uuid4())
    request.state.request_id = request_id

    start_time = time.perf_counter()

    if request.url.path.startswith("/ai/"):
        content_length = request.headers.get("content-length")
        if content_length and content_length.isdigit() and int(content_length) > 100_000:
            return error_response(
                request=request,
                status_code=413,
                code="PAYLOAD_TOO_LARGE",
                message="The AI business payload exceeds the 100 KB limit.",
            )
        body = await request.body()
        original_receive = request._receive
        delivered = False

        async def replay_body():
            nonlocal delivered
            if not delivered:
                delivered = True
                return {"type": "http.request", "body": body, "more_body": False}
            return await original_receive()

        request._receive = replay_body

    try:
        response = await call_next(request)

        duration_ms = round(
            (time.perf_counter() - start_time) * 1000,
            2,
        )

        response.headers["X-Request-ID"] = request_id

        logger.info(
            "request_id=%s method=%s path=%s status=%s duration_ms=%s content_type=%s content_length=%s",
            request_id,
            request.method,
            request.url.path,
            response.status_code,
            duration_ms,
            request.headers.get("content-type", "unknown"),
            request.headers.get("content-length", "unknown"),
        )

        return response

    except Exception:
        duration_ms = round(
            (time.perf_counter() - start_time) * 1000,
            2,
        )

        logger.exception(
            "request_id=%s method=%s path=%s failed duration_ms=%s",
            request_id,
            request.method,
            request.url.path,
            duration_ms,
        )

        raise


def error_response(
    request: Request,
    status_code: int,
    code: str,
    message: str,
    details: list | None = None,
):

    return JSONResponse(
        status_code=status_code,
        content={
            "error": {
                "code": code,
                "message": message,
                "details": details or [],
            }
        },
        headers={
            "X-Request-ID": getattr(
                request.state,
                "request_id",
                "unknown",
            )
        },
    )


@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request, exc):
    from fastapi.responses import JSONResponse

    try:
        submitted = await request.json()
        shape = sorted(submitted.keys()) if isinstance(submitted, dict) else type(submitted).__name__
    except Exception as error:
        position = getattr(error, "pos", "unknown")
        message = getattr(error, "msg", type(error).__name__)
        raw_body = await request.body()
        first_byte = raw_body[:1].hex() or "empty"
        shape = f"invalid-json:{message}@{position}:first-byte-{first_byte}"
    logger.warning(
        "request_id=%s validation_error_fields=%s payload_shape=%s",
        getattr(request.state, "request_id", "unknown"),
        [".".join(str(part) for part in error.get("loc", [])) for error in exc.errors()],
        shape,
    )

    safe_details = []

    for error in exc.errors():
        safe_details.append({
            "location": [
                str(part) for part in error.get("loc", [])
            ],
            "message": error.get("msg", "Invalid request."),
            "type": error.get("type", "validation_error"),
        })

    return JSONResponse(
        status_code=422,
        content={
            "error": {
                "code": "VALIDATION_ERROR",
                "message": "Request validation failed.",
                "details": safe_details,
            }
        },
    )



@app.exception_handler(Exception)
async def general_exception_handler(
    request: Request,
    exc: Exception,
):
    logger.exception(
        "Unhandled application exception. request_id=%s",
        getattr(request.state, "request_id", "unknown"),
    )

    return error_response(
        request=request,
        status_code=500,
        code="INTERNAL_SERVER_ERROR",
        message="An unexpected internal error occurred.",
    )


@app.exception_handler(HTTPException)
async def http_exception_handler(
    request: Request,
    exc: HTTPException,
):
    if exc.status_code == 503:
        code = "AI_SERVICE_NOT_CONFIGURED"
    elif exc.status_code == 502:
        code = "AI_PROVIDER_ERROR"
    elif exc.status_code == 504:
        code = "AI_PROVIDER_TIMEOUT"
    else:
        code = "HTTP_ERROR"

    return error_response(
        request=request,
        status_code=exc.status_code,
        code=code,
        message=str(exc.detail),
    )



@app.get("/health", tags=["Health"])
async def health_check():
    return {
        "status": "ok",
        "service": settings.app_name,
        "version": settings.app_version,
    }


@app.get("/ready", tags=["Health"])
async def readiness_check(request: Request):
    if settings.ai_mock_mode:
        return {
            "status": "ready",
            "mode": "mock",
        }

    is_configured = all(configured_value(value) for value in (
        settings.anthropic_api_key, settings.anthropic_model, settings.ai_service_token
    ))

    if not is_configured:
        return error_response(
            request=request,
            status_code=503,
            code="AI_SERVICE_NOT_CONFIGURED",
            message="The AI provider configuration is incomplete.",
        )

    return {
        "status": "ready",
        "mode": "provider",
    }


app.include_router(
    scenario_router,
    prefix="/ai",
    tags=["Scenario"],
    dependencies=[Depends(require_internal_service_token)],
)

app.include_router(
    kpi_router,
    prefix="/ai",
    tags=["KPI"],
    dependencies=[Depends(require_internal_service_token)],
)

app.include_router(
    demand_router,
    prefix="/ai",
    tags=["Demand"],
    dependencies=[Depends(require_internal_service_token)],
)

app.include_router(assistant_router, prefix="/ai", tags=["Assistant"],
                   dependencies=[Depends(require_internal_service_token)])
app.include_router(forecast_router, prefix="/ai", tags=["Forecasting"],
                   dependencies=[Depends(require_internal_service_token)])



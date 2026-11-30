# Stage 1: Build wheel dependencies for reproducible installation
FROM python:3.12-slim AS builder

WORKDIR /build

RUN pip install --no-cache-dir --upgrade pip

COPY requirements.txt .
RUN pip wheel --no-cache-dir --wheel-dir /wheels -r requirements.txt

# Stage 2: Minimal non-root runtime image
FROM python:3.12-slim AS runtime

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    DATABASE_URL=sqlite:////data/vanigrid.db \
    API_PORT=8000

WORKDIR /app

# Create non-root user and persistent data directory
RUN groupadd --gid 10001 vanigrid \
    && useradd --uid 10001 --gid vanigrid --shell /bin/false --create-home vanigrid \
    && mkdir -p /data \
    && chown -R vanigrid:vanigrid /data /app

COPY --from=builder /wheels /wheels
RUN pip install --no-cache-dir --no-index --find-links=/wheels /wheels/* \
    && rm -rf /wheels

COPY --chown=vanigrid:vanigrid app ./app

USER vanigrid

EXPOSE 8000

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health', timeout=3)"

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]

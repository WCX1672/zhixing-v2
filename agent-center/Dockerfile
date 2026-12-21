# AI 中台：FastAPI + LangGraph，SQLite 会话与记忆落在 /app/data
FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    TZ=Asia/Shanghai
WORKDIR /app
RUN groupadd --system zx && useradd --system --gid zx --home-dir /app zx
COPY pyproject.toml ./
COPY app ./app
RUN pip install --no-cache-dir . \
 && mkdir -p /app/data \
 && chown -R zx:zx /app
USER zx
EXPOSE 8090
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8090"]
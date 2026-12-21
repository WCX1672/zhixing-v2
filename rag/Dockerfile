# 知识库检索服务：FastAPI + SQLite FTS5，知识文档随镜像发布
FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    TZ=Asia/Shanghai
WORKDIR /app
RUN groupadd --system zx && useradd --system --gid zx --home-dir /app zx
COPY pyproject.toml ./
COPY app ./app
COPY docs ./docs
RUN pip install --no-cache-dir . \
 && mkdir -p /app/data \
 && chown -R zx:zx /app
USER zx
EXPOSE 8091
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8091"]
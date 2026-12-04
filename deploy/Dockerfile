FROM python:3.11-slim
WORKDIR /app
COPY techroute_backend/requirements*.txt /app/techroute_backend/
RUN pip install --no-cache-dir -r techroute_backend/requirements-full.txt
COPY --chown=10001:10001 techroute_backend /app/techroute_backend
COPY --chown=10001:10001 sam2-main/sam2 /app/sam2-main/sam2
COPY --chown=10001:10001 agentarts /app/agentarts
RUN mkdir -p /data && chown 10001:10001 /data
USER 10001:10001
ENV TECHROUTE_DATA_DIR=/data PYTHONUNBUFFERED=1 MKL_THREADING_LAYER=SEQUENTIAL
EXPOSE 8000
HEALTHCHECK --interval=30s --timeout=5s CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health/live',timeout=4)"
CMD ["python","-m","techroute_backend.launch_windows","--mode","api","--lan","--port","8000","--no-gui"]

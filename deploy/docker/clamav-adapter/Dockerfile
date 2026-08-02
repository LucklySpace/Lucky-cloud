FROM python:3.12-alpine

WORKDIR /app

COPY app.py /app/app.py

ENV CLAMAV_ADAPTER_PORT=8080

EXPOSE 8080

CMD ["python", "/app/app.py"]

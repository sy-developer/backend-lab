FROM postgres:17-alpine
# 처음 뜰 때 파일 이름 순서대로 실행된다
COPY *.sql /docker-entrypoint-initdb.d/

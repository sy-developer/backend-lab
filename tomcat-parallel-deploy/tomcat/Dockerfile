FROM tomcat:10.1.63-jdk21-temurin-noble AS build
COPY app /src
WORKDIR /src
# 같은 코드로 정상 WAR와 일부러 기동에 실패하는 WAR를 만든다
RUN mkdir -p war/WEB-INF/classes /wars \
 && javac -encoding UTF-8 -cp "$CATALINA_HOME/lib/servlet-api.jar" -d war/WEB-INF/classes src/lab/*.java \
 && jar cf /wars/app.war -C war . \
 && cp broken/fail-on-start war/WEB-INF/classes/ \
 && jar cf /wars/broken.war -C war .

FROM tomcat:10.1.63-jdk21-temurin-noble
COPY --from=build /wars /wars
COPY tomcat/tomcat-users.xml conf/tomcat-users.xml
# 이미지에 들어 있는 Manager를 켠다. 기본 설정이 localhost 접속만 받으므로 그대로 둔다.
# 새 버전이 뜨면 세션이 없는 옛 버전을 Tomcat이 알아서 내리게 한다(undeployOldVersions).
RUN cp -r webapps.dist/manager webapps/ \
 && sed -i 's/autoDeploy="true"/autoDeploy="true" undeployOldVersions="true"/' conf/server.xml \
 && grep -q undeployOldVersions conf/server.xml

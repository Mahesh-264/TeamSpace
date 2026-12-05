@echo off
setlocal
set BASE=%~dp0
set JAR=%BASE%.mvn\wrapper\maven-wrapper.jar
if not exist "%JAR%" (
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.3.2/maven-wrapper-3.3.2.jar' -OutFile '%JAR%'"
)
java -classpath "%JAR%" "-Dmaven.multiModuleProjectDirectory=%BASE%" org.apache.maven.wrapper.MavenWrapperMain %*
endlocal

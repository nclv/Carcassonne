@echo off
rem Hardened Maven launcher, see docs/how-to/harden-maven.md.
rem Works from any folder: it always builds the repository that contains this tools folder.
rem JDK: CARCASSONNE_JDK if set, otherwise JAVA_HOME. Maven version: tools\maven.version.
setlocal
if defined CARCASSONNE_JDK (set "JDK=%CARCASSONNE_JDK%") else (set "JDK=%JAVA_HOME%")
if not defined JDK (
    echo Set JAVA_HOME or CARCASSONNE_JDK to a JDK 25 folder. 1>&2
    exit /b 2
)
set /p MAVEN_VERSION=<"%~dp0maven.version"
set "MAVEN_HOME=%~dp0apache-maven-%MAVEN_VERSION%"
if not exist "%MAVEN_HOME%\bin\mvn.cmd" (
    echo Maven %MAVEN_VERSION% is not installed. Run tools\install-maven.ps1 first. 1>&2
    exit /b 2
)
set "JAVA_HOME=%JDK%"
set "MAVEN_OPTS=-Djava.awt.headless=true"
set "MAVEN_ARGS="
pushd "%~dp0.."
call "%MAVEN_HOME%\bin\mvn.cmd" --settings "%~dp0maven-settings.xml" -Dmaven.repo.local="%~dp0m2-repo" --strict-checksums --batch-mode --no-transfer-progress %*
set "RESULT=%ERRORLEVEL%"
popd
exit /b %RESULT%

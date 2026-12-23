@echo off
rem Runs the game from its jar with the JDK. This is the way to run it during development and in tests.
rem Builds the jar first (tests skipped) if target\carcassonne-*.jar does not exist.
rem JDK: CARCASSONNE_JDK if set, otherwise JAVA_HOME.
setlocal
if defined CARCASSONNE_JDK (set "JDK=%CARCASSONNE_JDK%") else (set "JDK=%JAVA_HOME%")
if not defined JDK (
    echo Set JAVA_HOME or CARCASSONNE_JDK to a JDK 25 folder. 1>&2
    exit /b 2
)
set "JAR="
for %%f in ("%~dp0..\target\carcassonne-*.jar") do set "JAR=%%~ff"
if not defined JAR (
    call "%~dp0mvnh.cmd" -DskipTests package || exit /b 1
    for %%f in ("%~dp0..\target\carcassonne-*.jar") do set "JAR=%%~ff"
)
if not defined JAR (
    echo No jar was built. 1>&2
    exit /b 1
)
"%JDK%\bin\java.exe" -jar "%JAR%"
exit /b %ERRORLEVEL%

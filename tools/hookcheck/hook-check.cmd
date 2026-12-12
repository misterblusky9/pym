@java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED --add-exports java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED "-Dhookcheck.home=%~dp0." "%~dp0HookCheck.java" %*

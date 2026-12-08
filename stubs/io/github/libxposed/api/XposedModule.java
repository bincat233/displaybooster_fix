package io.github.libxposed.api;
public abstract class XposedModule implements XposedModuleInterface {
    public final XposedInterface.HookBuilder hook(java.lang.reflect.Executable e) { throw new UnsupportedOperationException(); }
    public final void log(int prio, String tag, String msg) {}
    public final void log(int prio, String tag, String msg, Throwable t) {}
}

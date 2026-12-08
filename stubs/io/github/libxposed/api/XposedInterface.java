package io.github.libxposed.api;
public interface XposedInterface {
    interface HookBuilder { HookBuilder setPriority(int p); HookBuilder setId(String id); HookBuilder setExceptionMode(ExceptionMode m); HookHandle intercept(Hooker h); }
    interface HookHandle { void unhook(); }
    interface Hooker { Object intercept(Chain chain) throws Throwable; }
    interface Chain { Object getThisObject(); java.lang.reflect.Executable getExecutable(); Object getArg(int i); Object proceed() throws Throwable; }
    enum ExceptionMode { DEFAULT, PROTECTIVE, PASSTHROUGH }
}

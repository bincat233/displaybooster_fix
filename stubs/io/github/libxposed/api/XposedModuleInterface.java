package io.github.libxposed.api;
public interface XposedModuleInterface {
    interface PackageLoadedParam { String getPackageName(); ClassLoader getDefaultClassLoader(); boolean isFirstPackage(); }
    interface PackageReadyParam extends PackageLoadedParam { ClassLoader getClassLoader(); }
    interface ModuleLoadedParam { String getProcessName(); boolean isSystemServer(); }
    default void onModuleLoaded(ModuleLoadedParam p) {}
    default void onPackageLoaded(PackageLoadedParam p) {}
    default void onPackageReady(PackageReadyParam p) {}
}

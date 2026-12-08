package com.sonymobile.displaybooster.hook;

import android.content.Context;
import android.content.res.XmlResourceParser;
import android.util.Log;

import org.xmlpull.v1.XmlPullParser;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * 移植包把 1 VII 的 DisplayBooster 和 1 V 的 overlay 拼在一起，overlay 的
 * disp_panel_conf <Mode> 缺 set_fps → PanelMode.set_fps 全 -1 → getModeBySetFps() 恒 null
 * → 游戏增强器的 120Hz 请求被静默丢弃。
 *
 * 这里 replace hook 掉 PanelConfigParser.parse()：先让原逻辑正常解析（保持对象结构一致），
 * 然后读一遍同一个 XML，按 <Mode> 顺序把缺失的 set_fps 补进对应 PanelMode 实例。
 */
public class SetFpsHook extends XposedModule {
    private static final String TAG = "DispBoosterSetFps";
    private static final String TARGET = "com.sonymobile.displaybooster";
    private static final String PARSER = "com.sonymobile.displaybooster.config.PanelConfigParser";

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!TARGET.equals(param.getPackageName())) return;
        try {
            Class<?> parser = Class.forName(PARSER, false, param.getClassLoader());
            for (Method m : parser.getDeclaredMethods()) {
                if (!"parse".equals(m.getName()) || m.getParameterTypes().length != 2) continue;
                m.setAccessible(true);
                log(4, TAG, "hooking " + m);
                hook(m).setPriority(100).intercept(chain -> {
                    Object result = chain.proceed();
                    try {
                        fix(result, (Context) chain.getArg(0), (Integer) chain.getArg(1));
                    } catch (Throwable t) {
                        Log.e(TAG, "fix failed", t);
                    }
                    return result;
                });
            }
        } catch (Throwable t) {
            Log.e(TAG, "hook failed", t);
            log(6, TAG, "hook failed", t);
        }
    }

    private void fix(Object panelConfig, Context ctx, int xmlRes) throws Throwable {
        if (panelConfig == null) return;
        List<Object> modes = readModes(panelConfig);
        if (modes == null || modes.isEmpty()) {
            Log.e(TAG, "no modes in PanelConfig");
            return;
        }
        List<Integer> wanted = new ArrayList<>();
        XmlResourceParser xml = ctx.getResources().getXml(xmlRes);
        try {
            int depth = 0;
            int event;
            while ((event = xml.next()) != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    if ("Mode".equals(xml.getName())) {
                        int v = xml.getAttributeIntValue(
                                "http://schemas.android.com/apk/res-auto", "set_fps", -1);
                        wanted.add(v);
                    }
                }
            }
        } finally {
            xml.close();
        }
        Log.i(TAG, "xml modes=" + wanted.size() + " panel modes=" + modes.size());
        int n = Math.min(wanted.size(), modes.size());
        for (int i = 0; i < n; i++) {
            int cur = getInt(modes.get(i), "set_fps");
            if (cur != -1) continue;
            int v = wanted.get(i);
            if (v < 0) {
                int fpsMode = getInt(modes.get(i), "fps_mode");
                if (fpsMode == 100 || fpsMode == 1 || fpsMode == 2 || fpsMode == 3) v = 60;
                else if (fpsMode == 101 || fpsMode == 4 || fpsMode == 5 || fpsMode == 6) v = 120;
                else v = getInt(modes.get(i), "max_fps");
            }
            putFinalInt(modes.get(i), "set_fps", v);
            Log.i(TAG, "set_fps " + cur + " -> " + v + "  " + modes.get(i));
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> readModes(Object panelConfig) throws Exception {
        Field f = panelConfig.getClass().getDeclaredField("modes");
        f.setAccessible(true);
        Object v = f.get(panelConfig);
        return v instanceof List ? (List<Object>) v : null;
    }

    private static int getInt(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.getInt(o);
    }

    private static void putFinalInt(Object o, String name, int value) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        ClassLoader cl = o.getClass().getClassLoader();
        Class<?> u;
        Method getUnsafe, objectFieldOffset, putInt;
        try {
            u = Class.forName("sun.misc.Unsafe", false, cl);
            getUnsafe = u.getDeclaredMethod("getUnsafe");
            getUnsafe.setAccessible(true);
            u.getMethod("objectFieldOffset", Field.class);
            u.getMethod("putInt", Object.class, long.class, int.class);
        } catch (Throwable e) {
            u = Class.forName("jdk.internal.misc.Unsafe", false, cl);
            getUnsafe = u.getDeclaredMethod("getUnsafe");
            getUnsafe.setAccessible(true);
        }
        Object unsafe = getUnsafe.invoke(null);
        long off = (Long) u.getMethod("objectFieldOffset", Field.class).invoke(unsafe, f);
        u.getMethod("putInt", Object.class, long.class, int.class).invoke(unsafe, o, off, value);
    }

}

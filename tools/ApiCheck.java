import java.io.*;
import java.lang.reflect.*;
import java.net.*;

/** بررسی وجود عضوهای فریم‌ورک اندروید در android.jar مشخص (مثلاً API 27) با بازتاب */
public class ApiCheck {
    public static void main(String[] args) throws Exception {
        URLClassLoader cl = new URLClassLoader(new URL[]{new File(args[0]).toURI().toURL()}, null);
        BufferedReader br = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
        String line;
        int fail = 0, checked = 0;
        while ((line = br.readLine()) != null) {
            if (line.trim().isEmpty()) continue;
            String[] p = line.split("\t");
            String kind = p[0], cls = p[1], name = p[2], desc = p[3];
            String cn = cls.substring(1, cls.length() - 1).replace('/', '.');
            Class<?> c;
            try {
                c = Class.forName(cn, false, cl);
            } catch (Throwable t) {
                System.out.println("MISSING_CLASS\t" + cls + "\t" + t);
                fail++;
                continue;
            }
            checked++;
            if (kind.equals("M")) {
                try {
                    if (!hasMethod(c, name, desc, cl)) {
                        System.out.println("MISSING_METHOD\t" + cls + "." + name + desc);
                        fail++;
                    }
                } catch (Throwable t) {
                    System.out.println("ERR_METHOD\t" + cls + "." + name + desc + "\t" + t);
                    fail++;
                }
            } else if (kind.equals("F")) {
                if (!hasField(c, name)) {
                    System.out.println("MISSING_FIELD\t" + cls + "." + name + ":" + desc);
                    fail++;
                }
            }
        }
        System.out.println("API_CHECK checked=" + checked + " failures=" + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    static boolean hasMethod(Class<?> c, String name, String desc, ClassLoader cl) {
        String[] ps = params(desc);
        Class<?>[] pt = new Class<?>[ps.length];
        for (int i = 0; i < ps.length; i++) pt[i] = type(ps[i], cl);
        if (name.equals("<init>")) {
            for (Class<?> k = c; k != null; k = k.getSuperclass()) {
                try { k.getDeclaredConstructor(pt); return true; } catch (NoSuchMethodException e) {} catch (Throwable t) { return false; }
            }
            return false;
        }
        try { c.getMethod(name, pt); return true; } catch (Throwable t) {}
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try { k.getDeclaredMethod(name, pt); return true; } catch (NoSuchMethodException e) {} catch (Throwable t) { return false; }
        }
        for (Class<?> i : c.getInterfaces()) {
            if (hasMethod(i, name, desc, cl)) return true;
        }
        return false;
    }

    static boolean hasField(Class<?> c, String name) {
        try { c.getField(name); return true; } catch (Throwable t) {}
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try { k.getDeclaredField(name); return true; } catch (NoSuchFieldException e) {} catch (Throwable t) { return false; }
        }
        return false;
    }

    static String[] params(String desc) {
        int s = desc.indexOf('(') + 1, e = desc.indexOf(')');
        java.util.List<String> out = new java.util.ArrayList<>();
        int i = s;
        while (i < e) {
            int st = i;
            while (desc.charAt(i) == '[') i++;
            if (desc.charAt(i) == 'L') {
                i = desc.indexOf(';', i) + 1;
            } else {
                i++;
            }
            out.add(desc.substring(st, i));
        }
        return out.toArray(new String[0]);
    }

    static Class<?> type(String d, ClassLoader cl) {
        if (d.startsWith("[")) {
            String inner = d.substring(1);
            Class<?> t = type(inner, cl);
            return java.lang.reflect.Array.newInstance(t, 0).getClass();
        }
        switch (d) {
            case "V": return void.class;
            case "Z": return boolean.class;
            case "B": return byte.class;
            case "C": return char.class;
            case "S": return short.class;
            case "I": return int.class;
            case "J": return long.class;
            case "F": return float.class;
            case "D": return double.class;
            default:
                String cn = d.substring(1, d.length() - 1).replace('/', '.');
                try { return Class.forName(cn, false, cl); } catch (Throwable t) { throw new RuntimeException("نوع پیدا نشد: " + cn); }
        }
    }
}

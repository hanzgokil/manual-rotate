package com.hanz.glassrotate;

final class Root {
    static boolean run(String cmd) {
        try {
            Process p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            byte[] out = p.getInputStream().readAllBytes();
            int code = p.waitFor();
            if (code != 0) android.util.Log.e("GlassRotate", cmd + " -> " + new String(out));
            return code == 0;
        } catch (Exception e) {
            android.util.Log.e("GlassRotate", cmd, e);
            return false;
        }
    }
}

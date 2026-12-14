package com.pedrodalben.bigbangessentials.holograms.render;

import com.pedrodalben.bigbangessentials.holograms.api.HologramDefinition;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public record DisplayStyle(int brightness, int glow, int alignment, float x, float y, float z,
                           float pitch, float yaw, float roll, int duration, float lift) {
    public static final DisplayStyle DEFAULT = new DisplayStyle(-1,-1,0,1,1,1,0,0,0,0,0);

    public static DisplayStyle of(HologramDefinition def, long tick, boolean object) {
        Map<String,String> m = def.metadata();
        if (m.isEmpty()) return DEFAULT;
        var light = parts(m, "brightness", "auto");
        int brightness = light[0].equals("auto") ? -1 : bounded(light[0], 0, 15) << 4 | bounded(light[1], 0, 15) << 20;
        var glow = m.getOrDefault("visual.glow", "off");
        var rotation = parts(m, "rotation", "0 0 0");
        var scale = parts(m, "scale", "1 1 1");
        int align = switch (m.getOrDefault("visual.alignment", "center")) {
            case "left" -> 8;
            case "right" -> 16;
            case "center" -> 0;
            default -> throw new IllegalArgumentException("Use left, center ou right");
        };
        var anim = parts(m, "animation", "off 80");
        float angle = 0, lift = 0, pulse = 1;
        boolean animated = object && !anim[0].equals("off")
            && !def.flags().contains(com.pedrodalben.bigbangessentials.holograms.api.HologramFlag.DISABLE_ANIMATIONS)
            && !def.flags().contains(com.pedrodalben.bigbangessentials.holograms.api.HologramFlag.STATIC_CONTENT);
        if (animated) {
            int period = bounded(anim[1], 10, 72000);
            float phase = (float)(tick % period) / period;
            switch (anim[0]) {
                case "spin" -> angle = 360 * phase;
                case "float" -> lift = (float)Math.sin(phase * Math.PI * 2) * 0.18f;
                case "pulse" -> pulse = 1 + (float)Math.sin(phase * Math.PI * 2) * 0.12f;
                default -> throw new IllegalArgumentException("Use spin, float, pulse ou off");
            }
        }
        return new DisplayStyle(brightness, glow.equals("off") ? -1 : Integer.parseInt(glow.replace("#",""),16),
            align, number(scale[0],.05f,10)*pulse, number(scale[1],.05f,10)*pulse, number(scale[2],.05f,10)*pulse,
            number(rotation[0],-360,360), number(rotation[1],-360,360)+angle, number(rotation[2],-360,360),
            bounded(m.getOrDefault("visual.interpolate", animated ? "2" : "0"),0,1200),lift);
    }

    private static String[] parts(Map<String,String> m, String key, String fallback) {
        return m.getOrDefault("visual."+key, fallback).split(" ");
    }

    public static int bounded(String value, int min, int max) {
        int n = Integer.parseInt(value);
        if (n < min || n > max) throw new IllegalArgumentException("Intervalo permitido " + min + " a " + max);
        return n;
    }

    private static float number(String value, float min, float max) {
        float n = Float.parseFloat(value);
        if (!Float.isFinite(n) || n < min || n > max) throw new IllegalArgumentException("Valor fora do intervalo");
        return n;
    }

    public Vector3f scale(float base) { return new Vector3f(x*base,y*base,z*base); }

    public Quaternionf rotation() {
        return new Quaternionf().rotationYXZ((float)Math.toRadians(yaw), (float)Math.toRadians(pitch), (float)Math.toRadians(roll));
    }

    public Vector3f translation(RenderSnapshot snapshot) {
        var result = new Vector3f(0, lift, 0);
        if (snapshot.object() != null && snapshot.object().contentType() ==
            com.pedrodalben.bigbangessentials.holograms.api.HologramContentType.BLOCK) {
            float half = snapshot.scale()/2;
            result.add(half,half,half).sub(rotation().transform(scale(half)));
        }
        return result;
    }
}

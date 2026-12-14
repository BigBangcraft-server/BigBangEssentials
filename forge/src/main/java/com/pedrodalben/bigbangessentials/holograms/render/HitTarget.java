package com.pedrodalben.bigbangessentials.holograms.render;

import com.pedrodalben.bigbangessentials.holograms.api.HologramLine;

public record HitTarget(int page, int line, HologramLine source, double x, double y, double z,
                        float width, float height) {
    public static HitTarget forLine(RenderSnapshot snapshot, int page, int index, HologramLine line) {
        float size = snapshot.scale();
        float width = snapshot.object() != null ? size : Math.min(snapshot.lineWidth(),
            Math.max(12, snapshot.text().getString().length()*6)) * .025f * size;
        float height = snapshot.object() != null ? size : .25f * size;
        width = Math.min(6, Math.max(.2f,width * snapshot.style().x()));
        height = Math.min(5, Math.max(.15f,height * snapshot.style().y()));
        double center = line.contentType() == com.pedrodalben.bigbangessentials.holograms.api.HologramContentType.BLOCK ? size/2d : 0;
        return new HitTarget(page,index,line,snapshot.location().x()+snapshot.offsetX()+center,
            snapshot.location().y()+snapshot.offsetY()+center,snapshot.location().z()+snapshot.offsetZ()+center,width,height);
    }
}

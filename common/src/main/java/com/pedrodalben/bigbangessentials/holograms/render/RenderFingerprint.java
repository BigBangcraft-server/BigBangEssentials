package com.pedrodalben.bigbangessentials.holograms.render;

public record RenderFingerprint(
    long contentHash,
    int pageIndex,
    long transformHash
) {
    public static RenderFingerprint compute(RenderSnapshot snapshot, int pageIndex) {
        long contentHash = snapshot.text() != null ? snapshot.text().hashCode() : 0;
        if (snapshot.object() != null) contentHash = snapshot.object().persistentValue().hashCode();
        long transformHash = java.util.Objects.hash(snapshot.location(), snapshot.offsetX(), snapshot.offsetY(),
            snapshot.offsetZ(), snapshot.scale(), snapshot.lineWidth(), snapshot.textOpacity(),
            snapshot.backgroundColor(), snapshot.textFlags(), snapshot.viewRange(), snapshot.billboard());
        return new RenderFingerprint(contentHash, pageIndex, transformHash);
    }
}

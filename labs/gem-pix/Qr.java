package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.sun.jna.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Linux lab. QRcode from libqrencode 4, no file, command or network. */
final class Qr {
    interface Lib extends Library {
        Pointer QRcode_encodeData(int size,byte[] data,int version,int level);
        void QRcode_free(Pointer qr);
    }
    private static final Lib LIB=Native.load("libqrencode.so.4",Lib.class);

    static synchronized byte[] colors(String value) {
        if (value==null || value.isBlank() || value.length()>1024) throw new IllegalArgumentException();
        byte[] data=value.getBytes(StandardCharsets.UTF_8);
        Pointer qr=LIB.QRcode_encodeData(data.length,data,0,1);
        if (qr==null) throw new IllegalStateException();
        try {
            int width=qr.getInt(4);
            if (width<21 || width>120) throw new IllegalArgumentException("QR fora do mapa");
            byte[] modules=qr.getPointer(8).getByteArray(0,width*width);
            int scale=128/(width+8), margin=(128-width*scale)/2;
            byte[] pixels=new byte[128*128];
            Arrays.fill(pixels,(byte)34);
            for (int y=0;y<width*scale;y++) for (int x=0;x<width*scale;x++)
                if ((modules[(y/scale)*width+x/scale]&1)!=0) pixels[(y+margin)*128+x+margin]=119;
            return pixels;
        } finally { LIB.QRcode_free(qr); }
    }
}

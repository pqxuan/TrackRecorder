package cn.roadlog;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.SystemClock;
import android.util.Base64;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Single producer, one frame in flight. The WebView bridge runs outside the main thread. */
final class MovieWriter {
    static final int W = 720, H = 1280, FPS = 24, BPS = 4_000_000;
    private final File part, target;
    private final int expected;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    private final int width,height;
    private final int[] rgb;
    private MediaCodec codec;
    private MediaMuxer muxer;
    private int channel = -1, frames, samples;

    MovieWriter(File target, int count) throws IOException {
        this(target,count,W,H);
    }

    MovieWriter(File target,int count,int width,int height) throws IOException {
        if(width<16||height<16||width>1280||height>1280||((width|height)&1)!=0)throw new IOException("CONFIG");
        this.width=width;this.height=height;rgb=new int[width*height];
        this.target = target;
        expected = count;
        part = new File(target.getParentFile(), target.getName()+".part");
        if (count <= 0 || count > 180 * FPS) throw new IOException("CONFIG");
        if (target.getParentFile().getUsableSpace() < (long) BPS * count / FPS / 4 + 64L * 1024 * 1024)
            throw new IOException("SPACE");
        try {
            MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            format.setInteger(MediaFormat.KEY_BIT_RATE, BPS);
            format.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
            format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            muxer = new MediaMuxer(part.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        } catch (IOException | RuntimeException ex) {
            cancel();
            throw ex;
        }
    }

    private int input() throws IOException {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < deadline) {
            drain(false);
            int slot = codec.dequeueInputBuffer(10000);
            if (slot >= 0) return slot;
        }
        throw new IOException("CODEC_TIMEOUT");
    }

    void frame(String jpeg) throws IOException {
        byte[] bytes = Base64.decode(jpeg, Base64.DEFAULT);
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if(bitmap==null)throw new IOException("FRAME");
        try{frame(bitmap);}finally{bitmap.recycle();}
    }

    void frame(Bitmap bitmap) throws IOException {
        if(bitmap.getWidth()!=width||bitmap.getHeight()!=height||frames>=expected)
            throw new IOException("FRAME");
        bitmap.getPixels(rgb,0,width,0,0,width,height);
        int slot = input();
        Image image = codec.getInputImage(slot);
        if (image == null) throw new IOException("CODEC_COLOR");
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer y = planes[0].getBuffer(), u = planes[1].getBuffer(), v = planes[2].getBuffer();
        int ys = planes[0].getPixelStride(), us = planes[1].getPixelStride(), vs = planes[2].getPixelStride();
        for (int row = 0; row < height; row++) {
            int yi = y.position() + row * planes[0].getRowStride();
            int ui = u.position() + (row / 2) * planes[1].getRowStride();
            int vi = v.position() + (row / 2) * planes[2].getRowStride();
            for (int col = 0; col < width; col++) {
                int px = rgb[row * width + col], r = (px >> 16) & 255, g = (px >> 8) & 255, b = px & 255;
                y.put(yi + col * ys, (byte) (((66*r + 129*g + 25*b + 128) >> 8) + 16));
                if (((row | col) & 1) == 0) {
                    u.put(ui + col/2 * us, (byte) (((-38*r - 74*g + 112*b + 128) >> 8) + 128));
                    v.put(vi + col/2 * vs, (byte) (((112*r - 94*g - 18*b + 128) >> 8) + 128));
                }
            }
        }
        codec.queueInputBuffer(slot, 0, width*height*3/2, frames*1_000_000L/FPS, 0);
        frames++;
    }

    private void drain(boolean flush) throws IOException {
        long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            int out = codec.dequeueOutputBuffer(info, flush ? 10000 : 0);
            if (out == MediaCodec.INFO_TRY_AGAIN_LATER && !flush) return;
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                channel = muxer.addTrack(codec.getOutputFormat());
                muxer.start();
            }
            if (out < 0) continue;
            if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                ByteBuffer buf = codec.getOutputBuffer(out);
                if (buf == null || channel < 0) throw new IOException("CODEC_OUTPUT");
                muxer.writeSampleData(channel, buf, info);
                samples++;
            }
            codec.releaseOutputBuffer(out, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
        }
        throw new IOException("CODEC_TIMEOUT");
    }

    void finish() throws IOException {
        if (frames != expected) throw new IOException("FRAME");
        codec.queueInputBuffer(input(), 0, 0, frames*1_000_000L/FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
        drain(true);
        if (samples != expected) throw new IOException("FRAME");
        muxer.stop();
        release();
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private void release() {
        if (codec != null) try { codec.release(); } catch (RuntimeException ignored) {}
        if (muxer != null) try { muxer.release(); } catch (RuntimeException ignored) {}
        codec = null;
        muxer = null;
    }

    void cancel() {
        release();
        if (part.exists()) part.delete();
    }
}

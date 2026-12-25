package com.hsp.common.web;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import org.springframework.web.multipart.MultipartFile;

/**
 * The bytes of an uploaded file (B-061). Every upload is read here and nowhere else (build rule): {@code getBytes()}, {@code readAllBytes()},
 * {@code readNBytes()} and {@code transferTo()} read the temporary file in one piece, and Java then keeps a buffer as large as the file, outside
 * the heap, for the request thread. With 200 threads that filled the memory of the server.
 */
public final class UploadBytes {

    /** Java keeps a buffer of this size for each thread at most. */
    static final int PIECE = 8192;

    private UploadBytes() {}

    /** Everything that is in the file, also when it is shorter or longer than its announced size. How large it may be is the multipart limit of the server. */
    public static byte[] read(MultipartFile file) throws IOException {
        byte[] bytes = new byte[Math.toIntExact(file.getSize())];
        int length = 0;
        try (InputStream in = file.getInputStream()) {
            while (true) {
                if (length == bytes.length) {
                    int next = in.read();
                    if (next < 0) {
                        return bytes;
                    }
                    bytes = Arrays.copyOf(bytes, length + Math.max(PIECE, length / 2));
                    bytes[length++] = (byte) next;
                }
                int n = in.read(bytes, length, Math.min(PIECE, bytes.length - length));
                if (n < 0) {
                    return Arrays.copyOf(bytes, length);
                }
                length += n;
            }
        }
    }
}

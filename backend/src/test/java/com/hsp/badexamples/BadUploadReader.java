package com.hsp.badexamples;

import jakarta.servlet.http.Part;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Function;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/** B-061: an upload that is read past {@code UploadBytes}. */
public class BadUploadReader {

    public byte[] whole(MultipartFile file) throws IOException {
        return file.getBytes();
    }

    public byte[] stream(MultipartFile file) throws IOException {
        return file.getInputStream().readAllBytes();
    }

    public void copy(MultipartFile file, Path target) throws IOException {
        file.transferTo(target);
    }

    public Function<MultipartFile, Resource> reference() {
        return MultipartFile::getResource;
    }

    public byte[] part(Part part) throws IOException {
        return part.getInputStream().readAllBytes();
    }
}

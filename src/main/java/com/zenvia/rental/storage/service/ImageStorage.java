package com.zenvia.rental.storage.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

@Service
public class ImageStorage {
    private static final Logger log = LoggerFactory.getLogger(ImageStorage.class);
    private final Path directory;

    public ImageStorage(@Value("${zenvia.images.directory}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public List<String> save(List<MultipartFile> files) {
        if (files == null || files.isEmpty() || files.size() > 5) {
            throw new UploadException("Choose between one and five photos.");
        }
        List<Path> written = new ArrayList<>();
        // The file system does not participate in the database transaction.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    for (Path path : written) {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException failure) {
                            log.warn("Unable to clean up photo {}", path, failure);
                        }
                    }
                }
            }
        });
        for (MultipartFile file : files) {
            if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024) {
                throw new UploadException("Each photo must be nonempty and at most 5 MB.");
            }
            try (var stream = file.getInputStream();
                 var input = new MemoryCacheImageInputStream(stream)) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw new UploadException("Choose a valid JPEG or PNG photo.");
                ImageReader reader = readers.next();
                try {
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    if (!Set.of("jpeg", "png").contains(format)) {
                        throw new UploadException("Only JPEG and PNG photos are accepted.");
                    }
                    reader.setInput(input);
                    if ((long) reader.getWidth(0) * reader.getHeight(0) > 16_000_000) {
                        throw new UploadException("Use photos of at most 16 megapixels.");
                    }
                    // Decode and re-encode to discard metadata and any appended content.
                    var photo = reader.read(0);
                    Files.createDirectories(directory);
                    Path target = Files.createFile(directory.resolve(UUID.randomUUID() + "." + format));
                    written.add(target);
                    try (var output = Files.newOutputStream(target)) {
                        if (!ImageIO.write(photo, format, output)) throw new IOException("No image writer");
                    }
                } finally {
                    reader.dispose();
                }
            } catch (IOException | IllegalArgumentException failure) {
                throw new UploadException("Unable to save the photo. Check the file and storage settings.");
            }
        }
        return written.stream().map(path -> "/media/" + path.getFileName()).toList();
    }

    public Path resolve(String filename) {
        if (!filename.matches("[a-f0-9-]{36}\\.(jpeg|png)")) throw new IllegalArgumentException();
        return directory.resolve(filename);
    }
}

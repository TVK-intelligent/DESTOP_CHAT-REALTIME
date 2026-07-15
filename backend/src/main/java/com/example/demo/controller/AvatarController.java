package com.example.demo.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Dedicated controller to serve avatar images.
 * This replaces the generic resource handler for more control over error
 * handling.
 */
@Slf4j
@RestController
@RequestMapping("/api/avatars")
public class AvatarController {

    @GetMapping("/{filename}")
    public ResponseEntity<Resource> getAvatar(@PathVariable String filename) {
        try {
            // Validate filename to prevent directory traversal attacks
            if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
                log.warn("⚠️ Invalid filename format attempted: {}", filename);
                return ResponseEntity.badRequest().build();
            }

            // Construct the file path
            String projectRoot = System.getProperty("user.dir");
            Path avatarPath = Paths.get(projectRoot)
                    .getParent()
                    .resolve("uploads")
                    .resolve("avatars")
                    .resolve(filename);

            log.debug("🔍 Looking for avatar at: {}", avatarPath.toAbsolutePath());

            // Check if file exists
            if (!Files.exists(avatarPath)) {
                log.warn("❌ Avatar not found: {}", filename);
                return ResponseEntity.notFound().build();
            }

            // Check if it's a regular file
            if (!Files.isRegularFile(avatarPath)) {
                log.warn("❌ Path is not a regular file: {}", filename);
                return ResponseEntity.badRequest().build();
            }

            // Serve the file
            Resource resource = new FileSystemResource(avatarPath);
            log.info(" Serving avatar: {}", filename);
            return ResponseEntity.ok()
                    .header("Content-Type", "image/png")
                    .header("Cache-Control", "public, max-age=86400") // Cache for 24 hours
                    .body(resource);

        } catch (Exception e) {
            log.error("❌ Error serving avatar: {}", filename, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}

package com.medirag.backend.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class MediaTranscriptionService {
    @Value("${medirag.media.ffmpeg-command:ffmpeg}") private String ffmpeg;
    @Value("${medirag.media.whisper-command:whisper}") private String whisper;
    @Value("${medirag.media.timeout-seconds:600}") private long timeoutSeconds;
    public record Result(String text, List<String> warnings) {}

    public Result transcribe(byte[] bytes, String fileName, String contentType) {
        Path dir = null;
        try {
            dir = Files.createTempDirectory("medirag-media-");
            Path input = dir.resolve(safeName(fileName));
            Path audio = dir.resolve("audio.wav");
            Files.write(input, bytes);
            if (contentType != null && contentType.startsWith("video/")) {
                run(List.of(ffmpeg, "-y", "-i", input.toString(), "-vn", "-ac", "1", "-ar", "16000", audio.toString()));
            } else audio = input;
            run(List.of(whisper, audio.toString(), "--output_format", "txt", "--output_dir", dir.toString()));
            Path transcript = dir.resolve(stripExtension(audio.getFileName().toString()) + ".txt");
            return Files.exists(transcript)
                    ? new Result(Files.readString(transcript, StandardCharsets.UTF_8).trim(), List.of("Speech transcript requires review"))
                    : new Result("", List.of("Whisper produced no transcript"));
        } catch (Exception exception) {
            return new Result("", List.of("Media transcription unavailable: " + exception.getMessage()));
        } finally {
            if (dir != null) try (var files = Files.walk(dir)) {
                files.sorted((a, b) -> b.compareTo(a)).forEach(path -> { try { Files.deleteIfExists(path); } catch (IOException ignored) { } });
            } catch (IOException ignored) { }
        }
    }
    private void run(List<String> command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) { process.destroyForcibly(); throw new IOException("media command timed out"); }
        if (process.exitValue() != 0) throw new IOException("media command failed with exit code " + process.exitValue());
    }
    private String safeName(String name) { return name == null || name.isBlank() ? "input.bin" : name.replaceAll("[^a-zA-Z0-9._-]", "_"); }
    private String stripExtension(String name) { int dot = name.lastIndexOf('.'); return dot > 0 ? name.substring(0, dot) : name; }
}

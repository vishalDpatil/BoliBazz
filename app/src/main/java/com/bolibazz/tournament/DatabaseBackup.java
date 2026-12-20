package com.bolibazz.tournament;

import com.bolibazz.shared.ApiException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Full database backup before a permanent delete (C-64). Runs the command in BOLIBAZZ_BACKUP_COMMAND, where
 * {file} is replaced by the target file, e.g. {@code pg_dump --format=custom --file={file} postgresql://...}.
 * With no command set, permanent delete is refused: nothing is deleted without a backup.
 * shortcut: the command is split on spaces (no quoting); fine for pg_dump with a URL, revisit if paths need spaces.
 */
@Component
public class DatabaseBackup {

    private final String command;
    private final Path dir;

    public DatabaseBackup(@Value("${BOLIBAZZ_BACKUP_COMMAND:}") String command,
                          @Value("${bolibazz.backup-dir:backups}") String dir) {
        this.command = command.trim();
        this.dir = Path.of(dir);
    }

    /** Returns the backup file, or throws if the backup failed. */
    public String run() {
        if (command.isEmpty()) {
            throw ApiException.unprocessable("BACKUP_NOT_CONFIGURED",
                    "Backups aren't set up on this server, so permanent delete is off. Nothing was deleted.");
        }
        try {
            Files.createDirectories(dir);
            Path file = dir.resolve("bolibazz-" + Instant.now().toString().replace(':', '-') + ".dump").toAbsolutePath();
            List<String> args = new ArrayList<>();
            for (String part : command.split("\\s+")) {
                args.add(part.replace("{file}", file.toString()));
            }
            Process p = new ProcessBuilder(args).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(10, TimeUnit.MINUTES) || p.exitValue() != 0 || !Files.exists(file)) {
                p.destroyForcibly();
                throw failed();
            }
            return file.toString();
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw failed();
        }
    }

    private static ApiException failed() {
        return ApiException.unprocessable("BACKUP_FAILED", "The backup failed, so nothing was deleted. Try again or check the server.");
    }
}

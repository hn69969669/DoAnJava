package goctin.backup;

import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.io.EOFException;
import java.util.zip.ZipException;

@Controller
class BackupController {
    private final BackupService backup;

    BackupController(BackupService backup) { this.backup = backup; }

    @GetMapping("/backup")
    String page() { return "backup/backup"; }

    @GetMapping("/backup/export")
    ResponseEntity<?> export() throws IOException {
        try {
            return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=goctin-backup.zip")
                    .cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("application/zip"))
                    .body(backup.exportArchive());
        } catch (BackupFormatException ex) {
            return ResponseEntity.unprocessableContent().cacheControl(CacheControl.noStore())
                    .contentType(MediaType.parseMediaType("text/plain;charset=UTF-8"))
                    .body("Không thể xuất bản sao. " + ex.getMessage());
        }
    }

    @PostMapping("/backup/import")
    String restore(@RequestParam("archive") MultipartFile archive, Model model) throws IOException {
        try {
            var preview = backup.restore(archive.getBytes());
            model.addAttribute("databaseUrl", "jdbc:h2:file:" + preview.database().toString().replace('\\', '/') + ";IFEXISTS=TRUE;WRITE_DELAY=0");
            model.addAttribute("missingSourceCount", preview.missingSourceCount());
            model.addAttribute("missingSourceKeys", preview.listedMissingSourceKeys());
        } catch (BackupFormatException ex) {
            model.addAttribute("error", ex.getMessage());
        } catch (JacksonException | ZipException | EOFException ex) {
            model.addAttribute("error", "Tệp ZIP hoặc JSON của bản sao không hợp lệ.");
        }
        return "backup/backup";
    }
}

package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.shared.ApiException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TournamentUnitBranchCoverageTest {

    @Test
    void logoImages_coversValidationRotateAndExifBranches() throws Exception {
        assertThatThrownBy(() -> LogoImages.process(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[0])).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[LogoImages.MAX_BYTES + 1])).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> LogoImages.process(new byte[]{1, 2, 3, 4})).isInstanceOf(ApiException.class);

        // Corrupt PNG header
        byte[] badPng = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0, 0};
        assertThatThrownBy(() -> LogoImages.process(badPng)).isInstanceOf(ApiException.class);

        // Valid JPEG -> exifOrientation returns 1 when no EXIF
        BufferedImage img = new BufferedImage(32, 16, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream jpgOut = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", jpgOut);
        byte[] jpg = jpgOut.toByteArray();
        assertThat(LogoImages.exifOrientation(jpg)).isEqualTo(1);
        assertThat(LogoImages.process(jpg).width()).isEqualTo(LogoImages.SIZE);

        // WebP header check (unreadable content -> LOGO_UNREADABLE)
        byte[] badWebp = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 0};
        assertThatThrownBy(() -> LogoImages.process(badWebp)).isInstanceOf(ApiException.class);

        // Rotate orientations 1, 3, 6, 8
        assertThat(LogoImages.rotate(img, 1).getWidth()).isEqualTo(32);
        assertThat(LogoImages.rotate(img, 3).getWidth()).isEqualTo(32);
        assertThat(LogoImages.rotate(img, 6).getWidth()).isEqualTo(16);
        assertThat(LogoImages.rotate(img, 8).getWidth()).isEqualTo(16);
    }

    @Test
    void databaseBackup_coversUnconfiguredFailedAndSuccess(@TempDir Path tempDir) {
        DatabaseBackup unconfigured = new DatabaseBackup("   ", tempDir.toString());
        assertThatThrownBy(unconfigured::run).isInstanceOf(ApiException.class);

        DatabaseBackup badCmd = new DatabaseBackup("nonexistent-command-xyz-12345 {file}", tempDir.toString());
        assertThatThrownBy(badCmd::run).isInstanceOf(ApiException.class);

        // Command that exits 0 without creating {file} -> fails
        DatabaseBackup noFileCmd = new DatabaseBackup("cmd /c echo ok", tempDir.toString());
        assertThatThrownBy(noFileCmd::run).isInstanceOf(ApiException.class);

        // Command that creates {file} and exits 0 -> succeeds
        DatabaseBackup okCmd = new DatabaseBackup("cmd /c type nul > {file}", tempDir.toString());
        String created = okCmd.run();
        assertThat(Path.of(created)).exists();
    }
}

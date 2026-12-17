package dev.ccnc.rearcam;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Offline fit of upstream dark controls against a single-palette stock APK. Never writes the APK. */
public final class CameraFit {
    public static void main(String[] args) throws Exception {
        boolean strict = args.length == 3 && "--su2iev-260902".equals(args[2]);
        int matched = 0, expected = 0, groups = 0;
        try (ZipFile apk = new ZipFile(args[0])) {
            for (Map.Entry<String, LinkedHashMap<String, File>> group :
                    Skin.groups(new File(args[1])).entrySet()) {
                groups++;
                int fit = 0, total = 0;
                for (Map.Entry<String, File> entry : group.getValue().entrySet()) {
                    String name = entry.getKey();
                    if (strict && !name.startsWith(Skin.DAY)) throw new AssertionError(name);
                    if (!name.startsWith(Skin.DAY)) continue;
                    total++;
                    File dark = group.getValue().get(name.replace(Skin.DAY, Skin.NIGHT));
                    File art = dark == null ? entry.getValue() : dark;
                    ZipEntry original = apk.getEntry(name);
                    if (original == null) continue;
                    try (InputStream in = apk.getInputStream(original)) {
                        String diff = Skin.differs(Skin.read(in), Files.readAllBytes(art.toPath()));
                        if (diff == null) fit++;
                        else System.out.println("  " + name + " " + diff);
                    }
                }
                matched += fit;
                expected += total;
                System.out.printf("%s %d/%d%n", group.getKey(), fit, total);
            }
        }
        System.out.printf("Matched %d/%d in %d groups%n", matched, expected, groups);
        if (strict && (groups != 8 || matched != 54 || expected != 54))
            throw new AssertionError("Creta camera profile mismatch");
    }
}

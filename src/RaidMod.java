package raid;

import aml.api.AirshipsMod;
import aml.api.ModContext;
import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Apply only to the exact game classes used to build the patches. */
public final class RaidMod implements AirshipsMod {
    private static final String PREFIX = "com/zarkonnen/airships/";

    @Override public void initialize(ModContext context) throws Exception {
        Map<String,byte[]> originals = new LinkedHashMap<>();
        Map<String,byte[]> replacements = new LinkedHashMap<>();
        for (String target : new String[]{"Fleet", "WorldMap", "CampaignWorld", "City", "StrategicScreen",
                "TakeoverOptionsAdapter", "TakeoverOptionsAdapter$1", "CampaignWorld$51"}) {
            String name = PREFIX + target;
            try (InputStream source = ClassLoader.getSystemResourceAsStream(name + ".class");
                 InputStream resource = RaidMod.class.getResourceAsStream("/patches/" + target)) {
                if (source == null || resource == null) throw new IOException("Missing " + name);
                byte[] original = read(source);
                originals.put(name, original);
                replacements.put(name, apply(name, original, new DataInputStream(resource)));
            }
        }
        for (String name : originals.keySet()) {
            context.register(name, (loader, type, redef, domain, bytes) -> {
                if (!Arrays.equals(originals.get(name), bytes)) {
                    context.logger().severe("Raid conflicts with another transformer for " + name);
                    return null;
                }
                return replacements.get(name).clone();
            });
        }
    }

    private static byte[] read(InputStream source) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int count; (count = source.read(buffer)) != -1;) bytes.write(buffer, 0, count);
        return bytes.toByteArray();
    }

    private static byte[] apply(String name, byte[] original, DataInputStream patch) throws Exception {
        byte[] hash = new byte[32];
        patch.readFully(hash);
        if (!Arrays.equals(hash, MessageDigest.getInstance("SHA-256").digest(original))) {
            throw new IOException("Unsupported game build for " + name);
        }
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        for (int size; (size = patch.readInt()) != 0;) {
            if (size > 0) {
                result.write(original, patch.readInt(), size);
            } else {
                byte[] literals = new byte[-size];
                patch.readFully(literals);
                result.write(literals);
            }
        }
        patch.readFully(hash);
        byte[] patched = result.toByteArray();
        if (!Arrays.equals(hash, MessageDigest.getInstance("SHA-256").digest(patched))) {
            throw new IOException("Corrupt patch for " + name);
        }
        return patched;
    }
}

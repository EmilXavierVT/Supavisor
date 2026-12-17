package app.services.push;

import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.interfaces.*;

/** Run once on the deployment host. Never prints keys or overwrites an existing key file. */
public final class GeneratePushKeys {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Provide a new private environment-file path");
        WebPushTransport.registerProvider();
        var generator = KeyPairGenerator.getInstance("ECDH", "BC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var pair = generator.generateKeyPair();
        var encoder = Base64.getUrlEncoder().withoutPadding();
        String content = "WEB_PUSH_PUBLIC_KEY=" + encoder.encodeToString(Utils.encode((ECPublicKey) pair.getPublic()))
                + "\nWEB_PUSH_PRIVATE_KEY=" + encoder.encodeToString(Utils.encode((ECPrivateKey) pair.getPrivate()))
                + "\nWEB_PUSH_SUBJECT=https://supavisor.project-ice.dk\n";
        Path output = Path.of(args[0]);
        Files.createFile(output, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        Files.writeString(output, content);
        System.out.println("Web Push keys generated in private environment file");
    }
}

package sn.parkimarket.common.security;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import lombok.extern.slf4j.Slf4j;

/** Paire de clés RS256 des jetons d'accès, lue depuis des fichiers PEM (SEC-02). */
@Slf4j
record RsaKeys(RSAPublicKey publicKey, RSAPrivateKey privateKey) {

    private static final int KEY_SIZE = 2048;
    private static final String PRIVATE = "PRIVATE KEY";
    private static final String PUBLIC = "PUBLIC KEY";

    static RsaKeys load(JwtProperties properties) {
        Path privatePath = properties.privateKeyPath();
        Path publicPath = properties.publicKeyPath();
        try {
            if (properties.generateIfMissing() && !Files.exists(privatePath) && !Files.exists(publicPath)) {
                generate(privatePath, publicPath);
            }
            KeyFactory factory = KeyFactory.getInstance("RSA");
            return new RsaKeys(
                    (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(read(publicPath))),
                    (RSAPrivateKey) factory.generatePrivate(new PKCS8EncodedKeySpec(read(privatePath))));
        } catch (IOException ex) {
            throw new UncheckedIOException(
                    "Clés JWT illisibles (JWT_PRIVATE_KEY_PATH, JWT_PUBLIC_KEY_PATH) : " + ex.getMessage(), ex);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Clés JWT invalides : PEM PKCS#8 et X.509 attendus", ex);
        }
    }

    private static void generate(Path privatePath, Path publicPath) throws IOException, GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(KEY_SIZE);
        KeyPair pair = generator.generateKeyPair();
        write(privatePath, PRIVATE, pair.getPrivate().getEncoded());
        write(publicPath, PUBLIC, pair.getPublic().getEncoded());
        log.warn("Clés JWT de développement créées : {} et {}", privatePath, publicPath);
    }

    private static void write(Path path, String label, byte[] der) throws IOException {
        Files.createDirectories(path.toAbsolutePath().getParent());
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(der);
        Files.writeString(path, "-----BEGIN " + label + "-----\n" + body + "\n-----END " + label + "-----\n");
    }

    private static byte[] read(Path path) throws IOException {
        return Base64.getMimeDecoder()
                .decode(Files.readString(path)
                        .replaceAll("-----[A-Z0-9 ]+-----", "")
                        .strip());
    }

    /** La clé privée ne va jamais dans un journal (SEC-10). */
    @Override
    public String toString() {
        return "RsaKeys[…]";
    }
}

package sn.parkimarket.common.image;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Orientation notée par l'appareil photo dans un JPEG (balise EXIF 0x0112). Il faut l'appliquer aux
 * pixels avant d'effacer les métadonnées, sinon les photos de téléphone ressortent couchées.
 */
public final class ExifOrientation {

    public static final int NORMAL = 1;
    private static final int APP1 = 0xE1;
    private static final int START_OF_SCAN = 0xDA;
    private static final int EXIF_HEADER = 0x45786966;
    private static final int ORIENTATION_TAG = 0x0112;

    private ExifOrientation() {}

    /** @return une valeur de 1 à 8 ; 1 si le fichier n'en dit rien ou est mal formé */
    public static int of(byte[] jpeg) {
        try {
            ByteBuffer data = ByteBuffer.wrap(jpeg);
            data.position(2);
            while (data.remaining() >= 4) {
                if ((data.get() & 0xFF) != 0xFF) {
                    return NORMAL;
                }
                int marker = data.get() & 0xFF;
                if (marker == START_OF_SCAN) {
                    return NORMAL;
                }
                int length = data.getShort() & 0xFFFF;
                int next = data.position() + length - 2;
                if (marker == APP1 && length >= 16 && data.getInt() == EXIF_HEADER) {
                    data.getShort();
                    return read(data.slice(data.position(), next - data.position()));
                }
                data.position(next);
            }
            return NORMAL;
        } catch (IndexOutOfBoundsException | IllegalArgumentException | BufferUnderflowException ex) {
            return NORMAL;
        }
    }

    private static int read(ByteBuffer tiff) {
        tiff.order(tiff.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        int directory = tiff.getInt(4);
        int entries = tiff.getShort(directory) & 0xFFFF;
        for (int i = 0; i < entries; i++) {
            int entry = directory + 2 + i * 12;
            if ((tiff.getShort(entry) & 0xFFFF) == ORIENTATION_TAG) {
                int value = tiff.getShort(entry + 8) & 0xFFFF;
                return value >= 1 && value <= 8 ? value : NORMAL;
            }
        }
        return NORMAL;
    }
}

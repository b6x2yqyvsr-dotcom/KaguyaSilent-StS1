// Parse an atlas file with the game's libGDX parser, without creating textures.
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;

public class ValidateAtlas {
    public static void main(String[] args) {
        FileHandle file = new FileHandle(args[0]);
        try {
            TextureAtlas.TextureAtlasData data =
                    new TextureAtlas.TextureAtlasData(file, file.parent(), false);
            System.out.println("pages=" + data.getPages().size + " regions=" + data.getRegions().size);
            int shown = 0;
            for (TextureAtlas.TextureAtlasData.Region region : data.getRegions()) {
                if (shown++ < 5) System.out.println("region " + region.name + " -> page " + region.page.textureFile.name());
            }
        } catch (Throwable error) {
            System.out.println("FAILED: " + error);
            Throwable cause = error.getCause();
            while (cause != null) {
                System.out.println("  cause: " + cause);
                cause = cause.getCause();
            }
        }
    }
}

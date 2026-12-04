import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.esotericsoftware.spine.*;
import com.esotericsoftware.spine.attachments.*;
import java.util.*;

public final class ValidateKaguyaPlayback {
    public static void main(String[] args) {
        for (String folder : args) {
            FileHandle atlas = new FileHandle(folder + "/skeleton.atlas");
            Set<String> regions = new HashSet<String>();
            for (TextureAtlas.TextureAtlasData.Region r : new TextureAtlas.TextureAtlasData(atlas, atlas.parent(), false).getRegions()) {
                if (!r.page.textureFile.exists() || !regions.add(r.name)) throw new AssertionError(r.name);
            }
            AttachmentLoader loader = new AttachmentLoader() {
                public RegionAttachment newRegionAttachment(Skin skin, String name, String path) {
                    if (!regions.contains(path)) throw new AssertionError(path);
                    return new RegionAttachment(name);
                }
                public MeshAttachment newMeshAttachment(Skin s, String n, String p) { throw new AssertionError(n); }
                public BoundingBoxAttachment newBoundingBoxAttachment(Skin s, String n) { throw new AssertionError(n); }
                public PathAttachment newPathAttachment(Skin s, String n) { throw new AssertionError(n); }
            };
            SkeletonData data = new SkeletonJson(loader).readSkeletonData(new FileHandle(folder + "/skeleton.json"));
            for (Animation a : data.getAnimations()) {
                Skeleton skeleton = new Skeleton(data);
                AnimationState state = new AnimationState(new AnimationStateData(data));
                state.setAnimation(0, a.getName(), false);
                Set<String> visible = new HashSet<String>();
                for (int i = 0; i <= Math.ceil(a.getDuration() * 120) + 1; i++) {
                    state.apply(skeleton);
                    visible.add(skeleton.getSlots().first().getAttachment().getName());
                    state.update(1f / 120f);
                }
                if (visible.size() < 2) throw new AssertionError(folder + ": " + a.getName());
            }
            System.out.println("Playback OK: " + folder);
        }
    }
}

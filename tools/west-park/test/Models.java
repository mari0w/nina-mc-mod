import java.io.*;
import java.util.zip.*;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.cuboid.UnbakedCuboidGeometry;

public class Models {
    public static void main(String[] args) throws Exception {
        int models = 0, elements = 0;
        try (var zip = new ZipFile(args[0])) {
            for (var entry : zip.stream().toList()) {
                String name = entry.getName();
                if (!name.startsWith("assets/westlight/models/item/")) continue;
                try (var reader = new InputStreamReader(zip.getInputStream(entry))) {
                    var model = CuboidModel.fromStream(reader);
                    var parts = ((UnbakedCuboidGeometry)model.geometry()).elements();
                    if (parts.isEmpty() || zip.getEntry(name.replace("models/item/", "items/"))==null)
                        throw new AssertionError(name);
                    models++;
                    elements += parts.size();
                } catch (Exception e) {
                    throw new IOException(name, e);
                }
            }
        }
        if (models == 0) throw new AssertionError();
        System.out.println("MODELS " + models + " PARTS " + elements);
    }
}

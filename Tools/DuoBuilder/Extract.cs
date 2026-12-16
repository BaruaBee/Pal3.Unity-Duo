using System;
using System.IO;

// Compiled once per edition together with DuoAtlas from Art.ps1 and Atlas.cs.
// The caller supplies only the verified CPK names from the resource manifest.
internal static class Extract {
    static int Main(string[] args) {
        try {
            string root = args[0], work = args[1];
            string atlas = Directory.CreateDirectory(Path.Combine(work, "atlas")).FullName;
            string skin = Directory.CreateDirectory(Path.Combine(work, "skin")).FullName;
            DuoAtlas.Read(Path.Combine(root, "basedata", "basedata.cpk"), atlas);
            foreach (string name in File.ReadLines(Path.Combine(work, "scenes.txt"))) {
                if (name != Path.GetFileName(name) || !name.EndsWith(".cpk",StringComparison.OrdinalIgnoreCase))
                    throw new InvalidDataException(name);
                string dst = Path.Combine(work, "scenes", Path.GetFileNameWithoutExtension(name).ToLowerInvariant());
                Directory.CreateDirectory(dst);
                DuoAtlas.Read(Path.Combine(root, "scene", name), dst, true);
            }
            string[] ids = args[2].Split(',');
            DuoSprites.Export(atlas, skin, ids);
            foreach (string id in ids)
                if (!File.Exists(Path.Combine(skin, id+".png"))) throw new InvalidDataException(id);
            return 0;
        } catch (Exception e) {
            Console.Error.WriteLine(e);
            return 1;
        }
    }
}

import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/**
 * Development tool: compares jcz classic tile images with the tiles of the game to find the rotation of each image and
 * the colour transform that makes new tiles look like the existing ones.
 * Usage: java tools/TileImport.java fit JCZ_CLASSIC_DIR TILES_DIR REPORT_FILE
 * java tools/TileImport.java sheet EXPANSION_DIR SHEET_PNG
 * java tools/TileImport.java import EXPANSION_DIR TILES_DIR JCZ_ID=TileTypeName:IMAGE_COUNT...
 * java tools/TileImport.java art JCZ_PLUGIN_TILES_DIR TILES_DIR OUTPUT_DIR JCZ_BASIC_XML [JCZ_FOLDER...] (needs -cp target/classes)
 * With folders (for example GO) only the entries of these jcz folders are written.
 */
public class TileImport {
    private static final int SIZE = 500;
    private static final int ART_SIZE = 300;
    // jcz folder, jcz id and name of the file in the art set: the type name, plus a + for the variant with a printed pennant
    private static final String[][] ART = { { "BA", "C", "CastleWall" }, { "BA", "Cc+", "CastleEdge+" }, { "BA", "Cc.1", "CastleEdge" },
            { "BA", "CC.2", "CastleSidesEdge" }, { "BA", "Ccc+", "CastleCenterSide+" }, { "BA", "Ccc", "CastleCenterSide" },
            { "BA", "Cccc+", "CastleCenter+" }, { "BA", "CccR+", "CastleCenterEntry+" }, { "BA", "CccR", "CastleCenterEntry" },
            { "BA", "CcRr+", "CastleEdgeRoad+" }, { "BA", "CcRr", "CastleEdgeRoad" }, { "BA", "CFc+", "CastleTube+" },
            { "BA", "CFc.1", "CastleTube" }, { "BA", "CFC.2", "CastleSides" }, { "BA", "CRr", "CastleWallCurveRight" },
            { "BA", "CRRR", "CastleWallJunction" }, { "BA", "L", "Monastery" }, { "BA", "LR", "MonasteryRoad" }, { "BA", "RCr", "CastleWallRoad" },
            { "BA", "RFr", "Road" }, { "BA", "Rr", "RoadCurve" }, { "BA", "RrC", "CastleWallCurveLeft" }, { "BA", "RRR", "RoadJunctionSmall" },
            { "BA", "RRRR", "RoadJunctionLarge" },
            { "IC", "Cccc.c", "CathedralCenter" }, { "IC", "LRFR", "MonasteryRoadPair" }, { "IC", "CCC", "CastleTriple" },
            { "IC", "CCc+", "CastleEdgeAndSide" }, { "IC", "C!", "CastleWedge" }, { "IC", "CcR", "CastleEdgeEntry" },
            { "IC", "CRcR+", "CastleTubeEntriesPennant" }, { "IC", "RCc.i", "CastleEdgeEntryInn" }, { "IC", "RrC.i", "CastleWallCurveInn" },
            { "IC", "CcRr+.i", "CastleEdgeRoadInnPennant" }, { "IC", "RRR.i", "RoadJunctionSmallInn" }, { "IC", "RFr.i", "RoadInn" },
            { "IC", "Rr.i", "RoadCurveInn" }, { "IC", "CRCR", "CastleCrossing" }, { "IC", "RrRr", "RoadCurves" }, { "IC", "CCCC", "CastleSidesQuad" },
            { "AM", "A", "Abbey" }, { "AM", "LRRRR", "MonasteryCrossroads" }, { "AM", "R", "RoadFarmhouse" }, { "AM", "RC", "CastleGateRoadLeft" },
            { "AM", "RrC", "CastleGateCurveLeft" }, { "AM", "CRr", "CastleGateCurveRight" }, { "AM", "Rrr", "RoadRoundabout" },
            { "AM", "CCRR", "CastleCornerRoadEnds" }, { "AM", "CRcr+", "CastleTubeGatesPennant" }, { "AM", "C!+", "CastleArmsPennant" },
            { "AM", "C++", "CastleDoublePennant" }, { "AM", "CCc+", "CastleBridgeSidePennant" }, { "AM", "CCcc+", "CastleBridgeQuadPennant" },
            { "R1", "I.s", "RiverSpring" }, { "R1", "I.e", "RiverLake" }, { "R1", "CICI", "RiverCastles" }, { "R1", "CIRI", "RiverCastleRoad" },
            { "R1", "LIRI", "RiverMonasteryRoad" }, { "R1", "RIrI", "RiverRoadCross" }, { "R1", "IFI", "RiverStraight" },
            { "R1", "CcII", "RiverCastleCurve" }, { "R1", "RrII", "RiverRoadCurve" }, { "R1", "II", "RiverCurve" },
            { "TB", "Cc.g", "CastleEdgeGrain" }, { "TB", "Cc.w", "CastleEdgeWine" }, { "TB", "CCc.c", "CastleTubeBaseCloth" },
            { "TB", "CCc.w", "CastleTubeBaseWine" }, { "TB", "Ccc.g", "CastleCenterSideGrain" }, { "TB", "CcCC.c", "CastleThreeCloth" },
            { "TB", "CcRR!.c", "CastleEdgeRoadsCloth" }, { "TB", "CcRR.w", "CastleEdgeRoadsWine" }, { "TB", "CcRC.c", "CastleEdgeBaseRoadCloth" },
            { "TB", "CcRC.g", "CastleEdgeBaseRoadGrain" }, { "TB", "CcR.c", "CastleEdgeEntryCloth" }, { "TB", "CcR!.w", "CastleEdgeEntryWine" },
            { "TB", "CccR.w", "CastleCenterEntryWine" }, { "TB", "CcCc.w", "CastleCornersWine" }, { "TB", "CFc.w", "CastleTubeWine" },
            { "TB", "CR", "CastleWallRoadEnd" }, { "TB", "CRc.g", "CastleTubeEntryGrain" }, { "TB", "CRc.w", "CastleTubeEntryWine" },
            { "TB", "CRcR.w", "CastleTubeRoadsWine" }, { "TB", "LRRR", "MonasteryRoadsThree" }, { "TB", "RCc.g", "CastleEdgeRoadGrain" },
            { "TB", "RCc!.g", "CastleEdgeRoadGrainAlt" }, { "TB", "RRC", "CastleWallRoadsEnd" }, { "TB", "RRrr", "RoadCrossing" },
            { "GO", "LRr", "GoldMonasteryCurve" }, { "GO", "LCc", "GoldMonasteryCastle" }, { "GO", "LCcRr", "GoldMonasteryCastleRoad" },
            { "GO", "LRrRr", "GoldMonasteryRoads" }, { "GO", "RrRr", "GoldRoadCurves" }, { "GO", "CcRr", "GoldCastleEdgeRoad" },
            { "GO", "CRcr", "GoldCastleTubeRoads" }, { "GO", "RRrr.X", "GoldRoadCrossing" },
            { "TO", "C", "TowerCastleWall" }, { "TO", "CC.2", "TowerCastleSides" }, { "TO", "Cc", "TowerCastleEdge" },
            { "TO", "CccC+", "TowerCastleTwoCities" }, { "TO", "CccR", "TowerCastleCenterEntry" }, { "TO", "CcR!", "TowerCastleEdgeRoad" },
            { "TO", "CFR", "TowerCastleWallEntry" }, { "TO", "CRCr.2", "TowerCastleSidesRoad" }, { "TO", "CRcr", "TowerCastleTubeRoad" },
            { "TO", "F", "TowerField" }, { "TO", "L", "TowerMonastery" }, { "TO", "RCr", "TowerCastleWallRoad" },
            { "TO", "RR", "TowerRoadCurve" }, { "TO", "RrC", "TowerCastleWallCurve" }, { "TO", "RRR", "TowerRoadJunctionSmall" },
            { "TO", "RRRR.1", "TowerRoadJunctionLarge" }, { "TO", "RrRr.2", "TowerRoadCurves" } };
    // jcz id of the base game (folder BA) and the type of the game with the same design (plain variants only)
    private static final String[][] BASE = { { "L", "Monastery" }, { "LR", "MonasteryRoad" }, { "RCr", "CastleWallRoad" }, { "Cccc+", "CastleCenter" },
            { "CccR", "CastleCenterEntry" }, { "CFc.1", "CastleTube" }, { "Cc.1", "CastleEdge" }, { "CcRr", "CastleEdgeRoad" },
            { "Ccc", "CastleCenterSide" }, { "CRr", "CastleWallCurveRight" }, { "CRRR", "CastleWallJunction" }, { "RrC", "CastleWallCurveLeft" },
            { "C", "CastleWall" }, { "CFC.2", "CastleSides" }, { "CC.2", "CastleSidesEdge" }, { "RRRR", "RoadJunctionLarge" },
            { "RRR", "RoadJunctionSmall" }, { "Rr", "RoadCurve" }, { "RFr", "Road" } };

    public static void main(String[] args) throws IOException {
        if (args[0].equals("sheet")) {
            sheet(new File(args[1]), new File(args[2]));
            return;
        }
        if (args[0].equals("import")) {
            importTiles(new File(args[1]), new File(args[2]), java.util.Arrays.copyOfRange(args, 3, args.length));
            return;
        }
        if (args[0].equals("art")) {
            art(new File(args[1]), new File(args[2]), new File(args[3]), new File(args[4]),
                    java.util.Set.copyOf(java.util.Arrays.asList(java.util.Arrays.copyOfRange(args, 5, args.length))));
            return;
        }
        File jcz = new File(args[1], "BA");
        File tiles = new File(args[2]);
        double[] sumOurs = new double[6]; // mean r, g, b, std r, g, b
        double[] sumTheirs = new double[6];
        int count = 0;
        try (PrintWriter out = new PrintWriter(args[3], "UTF-8")) {
            for (String[] pair : BASE) {
                BufferedImage theirs = scale(ImageIO.read(new File(jcz, pair[0] + ".jpg")));
                BufferedImage ours = ImageIO.read(new File(tiles, pair[1] + "0.jpg"));
                int bestRotation = 0;
                double bestScore = -2;
                for (int rotation = 0; rotation < 4; rotation++) {
                    double score = correlation(rotate(theirs, rotation), ours);
                    if (score > bestScore) {
                        bestScore = score;
                        bestRotation = rotation;
                    }
                }
                BufferedImage aligned = rotate(theirs, bestRotation);
                double[] statsOurs = stats(ours);
                double[] statsTheirs = stats(aligned);
                for (int i = 0; i < 6; i++) {
                    sumOurs[i] += statsOurs[i];
                    sumTheirs[i] += statsTheirs[i];
                }
                count++;
                out.printf("%-8s -> %-22s rotation %d x90 clockwise, correlation %.3f%n", pair[0], pair[1], bestRotation, bestScore);
            }
            out.println();
            out.println("channel   mean ours  mean jcz   std ours  std jcz   gain   offset");
            String[] names = { "red", "green", "blue" };
            for (int c = 0; c < 3; c++) {
                double meanOurs = sumOurs[c] / count;
                double meanTheirs = sumTheirs[c] / count;
                double stdOurs = sumOurs[3 + c] / count;
                double stdTheirs = sumTheirs[3 + c] / count;
                double gain = stdOurs / stdTheirs;
                out.printf("%-8s %9.1f %9.1f %9.1f %9.1f %7.3f %8.1f%n", names[c], meanOurs, meanTheirs, stdOurs, stdTheirs, gain, meanOurs - gain * meanTheirs);
            }
        }
    }

    // gain and offset per channel from the fit mode, they make the jcz colours match the existing tiles
    private static final double[] GAIN = { 1.011, 0.898, 1.089 };
    private static final double[] OFFSET = { 5.2, 27.5, -19.0 };

    // Writes the jcz pictures of a set unchanged in colour but turned like the tiles of the game, without the meeple icon,
    // as 300 px JPEG files named by tile type. Pictures that no entry names are matched to the tiles of the game for a hint.
    private static void art(File plugin, File tiles, File output, File definitionFile, java.util.Set<String> only) throws IOException {
        String definitions = new String(java.nio.file.Files.readAllBytes(definitionFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        output.mkdirs();
        java.util.Set<String> mapped = new java.util.HashSet<>();
        for (String[] entry : ART) {
            if (!only.isEmpty() && !only.contains(entry[0])) {
                continue; // only the jcz folders that were named
            }
            File file = new File(new File(plugin, entry[0]), entry[1] + ".jpg");
            if (!file.exists()) {
                System.out.println("missing " + entry[0] + "/" + entry[1]);
                continue;
            }
            mapped.add(entry[0] + "/" + entry[1]);
            if (plugin.getParentFile().getName().equals("newart") && entry[0].equals("IC") && entry[1].equals("C!")) {
                System.out.println("skipped IC/C!: the new art draws the wedge on two sides, the game tile has one"); // the scan is used instead
                continue;
            }
            BufferedImage source = scale(ImageIO.read(file));
            String meeples = removeMeeples(source);
            String type = entry[2].endsWith("+") ? entry[2].substring(0, entry[2].length() - 1) : entry[2];
            BufferedImage ours = ImageIO.read(new File(tiles, type + "0.jpg"));
            int bestRotation = 0;
            double bestScore = -2;
            String edges = entry[0].equals("BA") ? definitionEdges(definitions, entry[1]) : null;
            for (int rotation = 0; rotation < 4; rotation++) {
                if (edges == null && rotation > 0) {
                    break; // the expansion pictures already show the tile as the game has it
                }
                if (edges != null && !turnedEdges(edges, rotation).equals(gameEdges(type))) {
                    continue; // the sides of the picture, turned, must carry the terrain that the game type has
                }
                double score = correlation(rotate(source, rotation), ours);
                if (score > bestScore) {
                    bestScore = score;
                    bestRotation = rotation;
                }
            }
            if (bestScore == -2) {
                System.out.println("no rotation of " + entry[0] + "/" + entry[1] + " has the sides " + gameEdges(type) + " of " + type + ", the picture has " + edges);
                continue;
            }
            BufferedImage aligned = rotate(source, bestRotation);
            BufferedImage small = new BufferedImage(ART_SIZE, ART_SIZE, BufferedImage.TYPE_INT_RGB);
            var graphics = small.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(aligned, 0, 0, ART_SIZE, ART_SIZE, null);
            graphics.dispose();
            writeJpeg(small, new File(output, entry[2] + ".jpg"));
            System.out.printf(java.util.Locale.ROOT, "%s/%s -> %s rotation %d correlation %.3f %s%n", entry[0], entry[1], entry[2], bestRotation, bestScore, meeples);
        }
        for (String folder : new String[] { "BA", "IC", "AM", "TB", "R1", "GO", "TO" }) {
            if (!only.isEmpty() && !only.contains(folder)) {
                continue;
            }
            File[] files = new File(plugin, folder).listFiles((dir, name) -> name.endsWith(".jpg"));
            if (files == null) {
                continue;
            }
            java.util.Arrays.sort(files);
            for (File file : files) {
                String id = file.getName().substring(0, file.getName().length() - 4);
                if (mapped.contains(folder + "/" + id)) {
                    continue;
                }
                BufferedImage source = scale(ImageIO.read(file));
                String best = "";
                double bestScore = -2;
                for (File candidate : tiles.listFiles((dir, name) -> name.endsWith("0.jpg"))) {
                    BufferedImage ours = ImageIO.read(candidate);
                    for (int rotation = 0; rotation < 4; rotation++) {
                        double score = correlation(rotate(source, rotation), ours);
                        if (score > bestScore) {
                            bestScore = score;
                            best = candidate.getName() + " rotation " + rotation;
                        }
                    }
                }
                System.out.printf(java.util.Locale.ROOT, "unmapped %s/%s: best %s correlation %.3f%n", folder, id, best, bestScore);
            }
        }
    }

    // the terrain of the sides north, east, south and west of a jcz tile, from its definition: C city, R road, F anything else
    private static String definitionEdges(String definitions, String id) {
        java.util.regex.Matcher tile = java.util.regex.Pattern.compile("<tile[^>]*id=\"" + java.util.regex.Pattern.quote(id) + "\"[^>]*>(.*?)</tile>", java.util.regex.Pattern.DOTALL)
                .matcher(definitions);
        if (!tile.find()) {
            return null;
        }
        char[] edges = { 'F', 'F', 'F', 'F' };
        java.util.regex.Matcher feature = java.util.regex.Pattern.compile("<(city|road)[^>]*>([^<]*)</\\1>").matcher(tile.group(1));
        while (feature.find()) {
            for (String side : feature.group(2).trim().split("\\s+")) {
                int index = "NESW".indexOf(side);
                if (side.length() == 1 && index >= 0) {
                    edges[index] = feature.group(1).equals("city") ? 'C' : 'R';
                }
            }
        }
        return new String(edges);
    }

    // the sides of a picture after quarter turns clockwise: the side that was west is north after one turn
    private static String turnedEdges(String edges, int quarterTurns) {
        char[] result = new char[4];
        for (int side = 0; side < 4; side++) {
            result[side] = edges.charAt(((side - quarterTurns) % 4 + 4) % 4);
        }
        return new String(result);
    }

    private static String gameEdges(String type) {
        carcassonne.model.terrain.TerrainType[] terrain = carcassonne.model.tile.TileType.valueOf(type).getTerrain();
        StringBuilder edges = new StringBuilder();
        for (int side = 0; side < 4; side++) {
            edges.append(terrain[side] == carcassonne.model.terrain.TerrainType.CASTLE ? 'C' : terrain[side] == carcassonne.model.terrain.TerrainType.ROAD ? 'R' : 'F');
        }
        return edges.toString();
    }

    private static void writeJpeg(BufferedImage image, File file) throws IOException {
        javax.imageio.ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        javax.imageio.ImageWriteParam parameters = writer.getDefaultWriteParam();
        parameters.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
        parameters.setCompressionQuality(0.92f);
        try (javax.imageio.stream.ImageOutputStream stream = ImageIO.createImageOutputStream(file)) {
            writer.setOutput(stream);
            writer.write(null, new javax.imageio.IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
    }

    private static void importTiles(File directory, File tiles, String[] entries) throws IOException {
        for (String entry : entries) {
            String id = entry.substring(0, entry.indexOf('='));
            String name = entry.substring(entry.indexOf('=') + 1, entry.indexOf(':'));
            int count = Integer.parseInt(entry.substring(entry.indexOf(':') + 1));
            BufferedImage source = scale(ImageIO.read(new File(directory, id + ".jpg")));
            System.out.println(id + ": " + removeMeeples(source));
            for (int rotation = 0; rotation < count; rotation++) {
                BufferedImage image = rotate(source, rotation);
                for (int y = 0; y < SIZE; y++) {
                    for (int x = 0; x < SIZE; x++) {
                        int rgb = image.getRGB(x, y);
                        int result = 0;
                        for (int c = 0; c < 3; c++) {
                            int value = (int) Math.round(GAIN[c] * ((rgb >> (16 - 8 * c)) & 0xFF) + OFFSET[c]);
                            result |= Math.max(0, Math.min(255, value)) << (16 - 8 * c);
                        }
                        image.setRGB(x, y, result);
                    }
                }
                writeJpeg(image, new File(tiles, name + rotation + ".jpg"));
            }
        }
    }

    // The jcz images show a green meeple icon on a field. It is found by its dark olive fill, grown to cover its light
    // outline and painted over with a patch of the same image whose surroundings match best. The Gold Mines pictures also
    // carry a dark green bar at an edge, it is removed the same way.
    private static String removeMeeples(BufferedImage image) {
        StringBuilder report = new StringBuilder();
        java.util.List<int[]> found = new java.util.ArrayList<>();
        findMarks(image, false, found, report);
        findMarks(image, true, found, report);
        return found.size() + " meeple(s) " + report;
    }

    private static void findMarks(BufferedImage image, boolean bar, java.util.List<int[]> found, StringBuilder report) {
        boolean[][] seed = new boolean[SIZE][SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int rgb = image.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                seed[y][x] = bar ? r < 165 && g > 90 && g < 185 && b < 110 && g - r > 8 && g - r < 60
                        : r < 150 && g > 135 && g < 180 && b < 105 && g - r > 20 && g - r < 55;
            }
        }
        boolean[][] seen = new boolean[SIZE][SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (!seed[y][x] || seen[y][x]) {
                    continue;
                }
                java.util.List<int[]> component = new java.util.ArrayList<>();
                java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
                queue.add(new int[] { x, y });
                seen[y][x] = true;
                int minX = x, maxX = x, minY = y, maxY = y;
                while (!queue.isEmpty()) {
                    int[] p = queue.poll();
                    component.add(p);
                    minX = Math.min(minX, p[0]);
                    maxX = Math.max(maxX, p[0]);
                    minY = Math.min(minY, p[1]);
                    maxY = Math.max(maxY, p[1]);
                    int[][] steps = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }, { 1, 1 }, { -1, -1 }, { 1, -1 }, { -1, 1 } };
                    for (int[] s : steps) {
                        int nx = p[0] + s[0];
                        int ny = p[1] + s[1];
                        if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && seed[ny][nx] && !seen[ny][nx]) {
                            seen[ny][nx] = true;
                            queue.add(new int[] { nx, ny });
                        }
                    }
                }
                int width = maxX - minX + 1;
                int height = maxY - minY + 1;
                double fill = component.size() / (double) (width * height);
                boolean thin = bar && component.size() >= 400 && fill > 0.35 && Math.min(width, height) >= 20 && Math.min(width, height) <= 55
                        && Math.max(width, height) >= 60 && Math.max(width, height) <= 110;
                if (thin) {
                    report.append(String.format("(bar %d,%d size %dx%d) ", minX, minY, width, height));
                    found.add(new int[] { minX, minY, maxX, maxY });
                    paintOver(image, component, minX, minY, maxX, maxY, report);
                    continue;
                }
                if (!bar && component.size() >= 300 && width >= 40 && width <= 62 && height >= 40 && height <= 64 && fill > 0.3) {
                    double outline = outlineShare(image, component, minX, minY, maxX, maxY);
                    report.append(String.format("(candidate %d,%d outline %.2f) ", minX, minY, outline));
                    if (outline < 0.2) {
                        continue;
                    }
                    found.add(new int[] { minX, minY, maxX, maxY });
                    paintOver(image, component, minX, minY, maxX, maxY, report);
                }
            }
        }
    }

    private static double outlineShare(BufferedImage image, java.util.List<int[]> component, int minX, int minY, int maxX, int maxY) {
        java.util.Set<Integer> inside = new java.util.HashSet<>();
        for (int[] p : component) {
            inside.add(p[1] * SIZE + p[0]);
        }
        int ring = 0;
        int light = 0;
        for (int y = Math.max(0, minY - 6); y <= Math.min(SIZE - 1, maxY + 6); y++) {
            for (int x = Math.max(0, minX - 6); x <= Math.min(SIZE - 1, maxX + 6); x++) {
                if (inside.contains(y * SIZE + x)) {
                    continue;
                }
                boolean near = false;
                for (int dy = -4; dy <= 4 && !near; dy++) {
                    for (int dx = -4; dx <= 4 && !near; dx++) {
                        near = inside.contains((y + dy) * SIZE + x + dx) && dx * dx + dy * dy <= 16;
                    }
                }
                if (near) {
                    ring++;
                    int rgb = image.getRGB(x, y);
                    if (((rgb >> 16) & 0xFF) > 195 && ((rgb >> 8) & 0xFF) > 215 && (rgb & 0xFF) > 140) {
                        light++;
                    }
                }
            }
        }
        return ring == 0 ? 0 : light / (double) ring;
    }

    private static void paintOver(BufferedImage image, java.util.List<int[]> component, int minX, int minY, int maxX, int maxY, StringBuilder report) {
        int full = 6;
        int fade = 9;
        int x0 = Math.max(0, minX - fade);
        int y0 = Math.max(0, minY - fade);
        int x1 = Math.min(SIZE - 1, maxX + fade);
        int y1 = Math.min(SIZE - 1, maxY + fade);
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        double[][] distance = new double[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double best = Double.MAX_VALUE;
                for (int[] p : component) {
                    double dx = p[0] - (x + x0);
                    double dy = p[1] - (y + y0);
                    best = Math.min(best, dx * dx + dy * dy);
                }
                distance[y][x] = Math.sqrt(best);
            }
        }
        double bestScore = Double.MAX_VALUE;
        int bestDx = 0;
        int bestDy = 0;
        double[] grass = new double[3]; // mean colour of the grassy part of the ring around the meeple
        int grassCount = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = image.getRGB(x + x0, y + y0);
                if (distance[y][x] > fade && distance[y][x] <= fade + 6 && ((rgb >> 8) & 0xFF) - ((rgb >> 16) & 0xFF) > 15) {
                    for (int c = 0; c < 3; c++) {
                        grass[c] += (rgb >> (16 - 8 * c)) & 0xFF;
                    }
                    grassCount++;
                }
            }
        }
        for (int dy = -230; dy <= 230; dy += 4) {
            for (int dx = -230; dx <= 230; dx += 4) {
                if (x0 + dx < 0 || y0 + dy < 0 || x1 + dx >= SIZE || y1 + dy >= SIZE || Math.abs(dx) < w && Math.abs(dy) < h) {
                    continue;
                }
                double score = 0;
                int n = 0;
                double[] inner = new double[3];
                int innerCount = 0;
                int notGrass = 0;
                boolean clean = true;
                for (int y = 0; y < h && clean; y++) {
                    for (int x = 0; x < w; x++) {
                        if (distance[y][x] > fade + 6) {
                            continue;
                        }
                        int a = image.getRGB(x + x0, y + y0);
                        int b = image.getRGB(x + x0 + dx, y + y0 + dy);
                        if (distance[y][x] > fade) { // ring around the patch: the source has to look the same
                            for (int c = 0; c < 3; c++) {
                                int d = ((a >> (16 - 8 * c)) & 0xFF) - ((b >> (16 - 8 * c)) & 0xFF);
                                score += d * d;
                            }
                            n++;
                        } else if (isMeepleLike(b)) { // the source must not contain another meeple
                            clean = false;
                            break;
                        } else {
                            for (int c = 0; c < 3; c++) {
                                inner[c] += (b >> (16 - 8 * c)) & 0xFF;
                            }
                            innerCount++;
                            if (((b >> 8) & 0xFF) - ((b >> 16) & 0xFF) <= 15) {
                                notGrass++;
                            }
                        }
                    }
                }
                if (!clean || n == 0 || innerCount == 0 || grassCount == 0 || notGrass > innerCount / 20) {
                    continue;
                }
                double colour = 0;
                for (int c = 0; c < 3; c++) {
                    double d = inner[c] / innerCount - grass[c] / grassCount;
                    colour += d * d;
                }
                score = score / n + 20 * colour;
                if (score < bestScore) {
                    bestScore = score;
                    bestDx = dx;
                    bestDy = dy;
                }
            }
        }
        if (bestScore == Double.MAX_VALUE && grassCount > 0) { // no clean patch in the image: grass with a little noise
            java.util.Random random = new java.util.Random(1);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    double d = distance[y][x];
                    if (d > fade) {
                        continue;
                    }
                    double alpha = d <= full ? 1 : (fade - d) / (fade - full);
                    int a = image.getRGB(x + x0, y + y0);
                    int result = 0;
                    double noise = (random.nextDouble() - 0.5) * 14;
                    for (int c = 0; c < 3; c++) {
                        int va = (a >> (16 - 8 * c)) & 0xFF;
                        double target = grass[c] / grassCount + noise;
                        result |= Math.max(0, Math.min(255, (int) Math.round(va + (target - va) * alpha))) << (16 - 8 * c);
                    }
                    image.setRGB(x + x0, y + y0, result);
                }
            }
            report.append("[box " + minX + "," + minY + " filled with grass] ");
            return;
        }
        BufferedImage copy = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        copy.getGraphics().drawImage(image, 0, 0, null);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double d = distance[y][x];
                if (d > fade) {
                    continue;
                }
                double alpha = d <= full ? 1 : (fade - d) / (fade - full);
                int a = copy.getRGB(x + x0, y + y0);
                int b = copy.getRGB(x + x0 + bestDx, y + y0 + bestDy);
                int result = 0;
                for (int c = 0; c < 3; c++) {
                    int va = (a >> (16 - 8 * c)) & 0xFF;
                    int vb = (b >> (16 - 8 * c)) & 0xFF;
                    result |= (int) Math.round(va + (vb - va) * alpha) << (16 - 8 * c);
                }
                image.setRGB(x + x0, y + y0, result);
            }
        }
        report.append(String.format("[box %d,%d-%d,%d from offset %d,%d ring error %.0f] ", minX, minY, maxX, maxY, bestDx, bestDy, bestScore / 3));
    }

    private static boolean isMeepleLike(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return r < 150 && g > 135 && g < 180 && b < 105 && g - r > 20 && g - r < 55;
    }

    private static void sheet(File directory, File output) throws IOException {
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".jpg"));
        java.util.Arrays.sort(files);
        int cell = 240;
        int columns = 5;
        int rows = (files.length + columns - 1) / columns;
        BufferedImage result = new BufferedImage(columns * cell, rows * (cell + 20), BufferedImage.TYPE_INT_RGB);
        var graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setColor(java.awt.Color.WHITE);
        graphics.fillRect(0, 0, result.getWidth(), result.getHeight());
        for (int i = 0; i < files.length; i++) {
            int x = i % columns * cell;
            int y = i / columns * (cell + 20);
            graphics.drawImage(ImageIO.read(files[i]), x + 2, y + 20, cell - 4, cell - 4, null);
            graphics.setColor(java.awt.Color.BLACK);
            graphics.drawString(files[i].getName().replace(".jpg", ""), x + 6, y + 14);
        }
        graphics.dispose();
        ImageIO.write(result, "png", output);
    }

    private static BufferedImage scale(BufferedImage source) {
        BufferedImage result = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        var graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.drawImage(source, 0, 0, SIZE, SIZE, null);
        graphics.dispose();
        return result;
    }

    private static BufferedImage rotate(BufferedImage source, int quarterTurns) {
        BufferedImage result = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        var graphics = result.createGraphics();
        AffineTransform transform = AffineTransform.getQuadrantRotateInstance(quarterTurns, SIZE / 2.0, SIZE / 2.0);
        graphics.drawImage(source, transform, null);
        graphics.dispose();
        return result;
    }

    private static double luminance(int rgb) {
        return 0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF);
    }

    // normalized cross-correlation of the luminance, the centre part only, as the border differs between artworks
    private static double correlation(BufferedImage a, BufferedImage b) {
        int margin = SIZE / 8;
        double sumA = 0, sumB = 0, sumAA = 0, sumBB = 0, sumAB = 0;
        int n = 0;
        for (int y = margin; y < SIZE - margin; y++) {
            for (int x = margin; x < SIZE - margin; x++) {
                double va = luminance(a.getRGB(x, y));
                double vb = luminance(b.getRGB(x, y));
                sumA += va;
                sumB += vb;
                sumAA += va * va;
                sumBB += vb * vb;
                sumAB += va * vb;
                n++;
            }
        }
        double cov = sumAB / n - (sumA / n) * (sumB / n);
        double varA = sumAA / n - (sumA / n) * (sumA / n);
        double varB = sumBB / n - (sumB / n) * (sumB / n);
        return cov / Math.sqrt(varA * varB);
    }

    private static double[] stats(BufferedImage image) {
        double[] sum = new double[3];
        double[] sumSquares = new double[3];
        int margin = SIZE / 8;
        int n = 0;
        for (int y = margin; y < SIZE - margin; y++) {
            for (int x = margin; x < SIZE - margin; x++) {
                int rgb = image.getRGB(x, y);
                for (int c = 0; c < 3; c++) {
                    int value = (rgb >> (16 - 8 * c)) & 0xFF;
                    sum[c] += value;
                    sumSquares[c] += value * value;
                }
                n++;
            }
        }
        double[] result = new double[6];
        for (int c = 0; c < 3; c++) {
            result[c] = sum[c] / n;
            result[3 + c] = Math.sqrt(sumSquares[c] / n - result[c] * result[c]);
        }
        return result;
    }
}

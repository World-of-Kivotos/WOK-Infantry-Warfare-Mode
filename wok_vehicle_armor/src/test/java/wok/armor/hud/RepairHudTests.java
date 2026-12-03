package wok.armor.hud;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;
import static wok.armor.hud.RepairHudUpdate.Part;
import static wok.armor.hud.RepairHudUpdate.Reading;

public final class RepairHudTests {
    private static int checks;

    public static void main(String[] args) throws IOException {
        check(RepairHudUpdate.progress(50, 100) == 500, "half damaged starts at half");
        check(RepairHudUpdate.progress(Math.nextDown(100f), 100) < 1000, "100% only appears at full health");
        check(RepairHudUpdate.progress(100, 100) == 1000, "full health");
        check(RepairHudUpdate.progress(-1, 100) == 0, "destroyed health renders empty");

        var hp = new EnumMap<Part, Integer>(Part.class);
        hp.put(Part.LEFT_TRACK, 600);
        hp.put(Part.RIGHT_TRACK, 50);
        hp.put(Part.TURRET, 500);
        hp.put(Part.MAIN_ENGINE, 300);
        hp.put(Part.SUB_ENGINE, 1000);

        RepairHudSession left = new RepairHudSession();
        left.stroke(Part.LEFT_TRACK.mask(), 1);
        check(left.next(1, mask -> readings(hp, mask)).equals(List.of(new Reading(Part.LEFT_TRACK, 600))),
            "left track session shows only the left track");
        RepairHudSession right = new RepairHudSession();
        right.stroke(Part.RIGHT_TRACK.mask(), 2);
        check(right.next(2, mask -> readings(hp, mask)).equals(List.of(new Reading(Part.RIGHT_TRACK, 50))),
            "new right track target shows immediately");

        RepairHudSession empty = new RepairHudSession();
        empty.stroke(0, 10);
        check(empty.next(10, mask -> readings(hp, mask)) == null, "ordinary hits to a full target show nothing");
        RepairHudSession body = new RepairHudSession();
        int work = Part.TURRET.mask() | Part.MAIN_ENGINE.mask();
        body.stroke(work, 3);
        check(body.next(3, mask -> readings(hp, mask)).equals(List.of(new Reading(Part.TURRET, 500),
            new Reading(Part.MAIN_ENGINE, 300))), "body shows separate damaged rows and skips the healthy sub engine");
        hp.put(Part.MAIN_ENGINE, 350);
        body.stroke(Part.MAIN_ENGINE.mask(), 4);
        check(body.next(4, mask -> readings(hp, mask)) == null, "ordinary updates are throttled");
        hp.put(Part.TURRET, 1000);
        body.stroke(Part.MAIN_ENGINE.mask(), 5);
        check(body.next(5, mask -> readings(hp, mask)).equals(List.of(new Reading(Part.TURRET, 1000),
            new Reading(Part.MAIN_ENGINE, 350))), "completed turret remains visible beside the active engine");
        hp.put(Part.MAIN_ENGINE, 1000);
        body.stroke(Part.MAIN_ENGINE.mask(), 6);
        var completed = body.next(6, mask -> readings(hp, mask));
        var packet = new RepairHudUpdate(42, new UUID(12, 34), completed);
        check(packet.complete(), "last damaged row finishing completes the session");
        check(roundTrip(packet).equals(packet), "packet preserves target identity, part keys and progress");
        check(roundTrip(RepairHudUpdate.CLEAR).equals(RepairHudUpdate.CLEAR), "clear packet round trip");
        body.stroke(0, 7);
        check(body.next(7, mask -> readings(hp, mask)) == null, "continued spraying at full health does not refresh completion");
        check(!body.expired(16) && body.expired(17), "no valid hits for half a second expires the session");

        RepairHudSession first = new RepairHudSession();
        RepairHudSession second = new RepairHudSession();
        first.stroke(Part.MAIN_ENGINE.mask(), 20);
        second.stroke(Part.MAIN_ENGINE.mask(), 20);
        hp.put(Part.MAIN_ENGINE, 740);
        check(first.next(20, mask -> readings(hp, mask)).equals(second.next(20, mask -> readings(hp, mask))),
            "both welders read the same component health after the tick");
        RepairHudSession resumed = new RepairHudSession();
        resumed.stroke(Part.MAIN_ENGINE.mask(), 32);
        check(resumed.next(32, mask -> readings(hp, mask)).equals(List.of(new Reading(Part.MAIN_ENGINE, 740))),
            "resuming starts from preserved part health");
        verifyForgeWiring();
        System.out.println("PASS: " + checks + " repair HUD assertions (progress, sessions and packet codec).");
    }

    private static void verifyForgeWiring() throws IOException {
        ClassNode network = readClass("RepairHudNetwork.class");
        var fields = new java.util.HashSet<String>();
        for (var method : network.methods) {
            for (var instruction : method.instructions) {
                if (instruction instanceof FieldInsnNode field) fields.add(field.owner + "." + field.name);
            }
        }
        check(fields.contains("net/minecraftforge/network/NetworkDirection.PLAY_TO_CLIENT"), "HUD packet only travels to the client");
        check(fields.contains("net/minecraftforge/network/PacketDistributor.PLAYER")
            && fields.stream().filter(s -> s.startsWith("net/minecraftforge/network/PacketDistributor.")).count() == 1,
            "HUD packet targets the repairing player and is never broadcast");
        ClassNode overlay = readClass("RepairHudOverlay.class");
        var subscriber = overlay.visibleAnnotations.stream().filter(a -> a.desc.endsWith("$EventBusSubscriber;")).findFirst().orElseThrow();
        check(subscriber.values.stream().anyMatch(value -> value instanceof List<?> values
            && values.stream().anyMatch(side -> side instanceof String[] pair && pair[1].equals("CLIENT"))),
            "Forge only loads HUD subscriber on a physical client");
    }

    private static ClassNode readClass(String name) throws IOException {
        try (var input = RepairHudTests.class.getResourceAsStream(name)) {
            ClassNode node = new ClassNode();
            new ClassReader(input).accept(node, 0);
            return node;
        }
    }

    private static List<Reading> readings(EnumMap<Part, Integer> hp, int mask) {
        List<Reading> rows = new ArrayList<>();
        for (Part part : Part.values()) {
            if ((mask & part.mask()) != 0) rows.add(new Reading(part, hp.get(part)));
        }
        return rows;
    }

    private static RepairHudUpdate roundTrip(RepairHudUpdate input) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            RepairHudUpdate.encode(input, buffer);
            return RepairHudUpdate.decode(buffer);
        } finally {
            buffer.release();
        }
    }

    private static void check(boolean match, String label) {
        if (!match) throw new AssertionError(label);
        checks++;
    }
}

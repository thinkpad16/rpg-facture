package com.example.mod_template.farmer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** Ordered scions for rendering, canonical identity for discoveries. No per-seed UUIDs. */
public record SeedGenome(String seed, List<String> crops, int traits, int generation, int targetGrade, boolean singleUse) {
    public SeedGenome(String seed, List<String> crops, int traits, int generation) {
        this(seed,crops,traits,generation,0,false);
    }
    public SeedGenome upgrade(int stars) {
        if (!stable() || singleUse || stars < 2 || stars > 4) throw new IllegalArgumentException("Invalid promotion");
        return new SeedGenome(seed,crops,traits,0,stars,false);
    }
    public SeedGenome forOneHarvest() {
        return new SeedGenome(seed,crops,traits,generation,targetGrade,true);
    }
    public boolean rareTrial() { return !stable() && targetGrade >= 3; }
    public static int gradeLevel(int stars) {
        return stars >= 4 ? 70 : stars == 3 ? 35 : stars == 2 ? 15 : 10;
    }
    public boolean canCrossForGrade(SeedGenome donor, int stars, int donorStars) {
        return donor != null && stable() && donor.stable() && !singleUse && !donor.singleUse
            && stars == donorStars && stars >= 1 && stars < 4 && seed.equals(donor.seed)
            && traits != donor.traits;
    }
    public static final int FINE = 1, YIELD = 2, HARDY = 4, NEIGHBOUR = 8, SOIL = 32;
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    public SeedGenome {
        crops = List.copyOf(crops);
        if (!ID.matcher(seed).matches() || crops.isEmpty() || crops.size() > 4
                || crops.stream().distinct().count() != crops.size() || crops.stream().anyMatch(id -> !ID.matcher(id).matches())
                || traits <= 0 || traits > 47 || (traits & 16) != 0 || (traits & 7) == 0 || Integer.bitCount(traits) > 4
                || targetGrade < 0 || targetGrade == 1 || targetGrade > 4
                || generation < 0 || generation > required(crops.size(), traits) + extra(targetGrade)) {
            throw new IllegalArgumentException("Invalid seed line");
        }
    }

    public static int required(int crops, int traits) {
        return Math.min(12, crops + Integer.bitCount(traits) - 1 + Integer.bitCount(traits >> 3)
                + (crops >= 3 ? 1 : 0) + (Integer.bitCount(traits) == 4 ? 1 : 0));
    }

    private static int extra(int stars) { return Math.max(0, stars - 1) * 2; }
    public int target() { return required(crops.size(), traits) + extra(targetGrade); }
    public boolean stable() { return generation == target(); }
    public boolean has(int trait) { return (traits & trait) != 0; }
    public int level() {
        int base = switch (crops.size()) { case 4 -> 95; case 3 -> 70; case 2 -> 25; default -> 10; };
        int genes = switch (Integer.bitCount(traits)) { case 4 -> 100; case 3 -> 85; case 2 -> 40; default -> 10; };
        return Math.max(Math.max(base, genes), Math.max(gradeLevel(targetGrade), traits >= 8 ? 55 : 0));
    }

    public SeedGenome previous() {
        return stable() || generation == 0 ? this : new SeedGenome(seed, crops, traits, generation - 1,targetGrade,singleUse);
    }

    public SeedGenome next() {
        return stable() ? this : new SeedGenome(seed, crops, traits, generation + 1,targetGrade,singleUse);
    }

    public SeedGenome graft(String crop) {
        var ids = new ArrayList<>(crops);
        ids.add(crop);
        return new SeedGenome(seed, ids, traits, 0);
    }

    public String key() {
        return String.join(",", crops.stream().sorted().toList()) + "|" + traits;
    }

    public String encode() {
        return seed + ";" + String.join(",", crops) + ";" + traits + ";" + generation + ";" + targetGrade + ";" + (singleUse ? 1 : 0);
    }

    public static Optional<SeedGenome> decode(String data) {
        if (data.isEmpty() || data.length() > 1024) return Optional.empty();
        String[] parts = data.split(";", -1);
        if (parts.length != 4 && parts.length != 6) return Optional.empty();
        if (parts.length == 6 && !"0".equals(parts[5]) && !"1".equals(parts[5])) return Optional.empty();
        try {
            return Optional.of(new SeedGenome(parts[0], List.of(parts[1].split(",", -1)),
                    Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                    parts.length == 6 ? Integer.parseInt(parts[4]) : 0, parts.length == 6 && "1".equals(parts[5])));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}

package com.example.mod_template.research;

import java.util.Random;
import java.util.UUID;

/**
 * Three powders in order, by their place in the discovery's list, and what the flask said: {@code right} stand where they
 * should, {@code near} belong to the drink but elsewhere.
 */
public record Mix(int a, int b, int c, int right, int near) {

    /** The three powders of one alchemist's discovery: their own in every world, the same for them every time. */
    public static Mix secret(long seed, UUID who, String recipe, int powders) {
        Random r = new Random(seed * 31 + who.getMostSignificantBits() * 17 + who.getLeastSignificantBits() + recipe.hashCode() * 0x9E3779B9L);
        r.nextInt(); // the first number of close seeds is too much alike
        int n = Math.max(1, powders);
        return new Mix(r.nextInt(n), r.nextInt(n), r.nextInt(n), 3, 0);
    }

    /** What this mix shows against the secret. */
    public static Mix tried(Mix secret, int a, int b, int c) {
        int[] want = {secret.a, secret.b, secret.c};
        int[] got = {a, b, c};
        int right = 0;
        for (int i = 0; i < 3; i++) {
            if (want[i] == got[i]) {
                right++;
                want[i] = -1;
                got[i] = -2;
            }
        }
        int near = 0;
        for (int g : got) {
            for (int i = 0; i < 3 && g >= 0; i++) {
                if (want[i] == g) {
                    near++;
                    want[i] = -1;
                    break;
                }
            }
        }
        return new Mix(a, b, c, right, near);
    }

    public boolean solved() {
        return right == 3;
    }
}

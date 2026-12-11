package com.jagex.game.runetek6.config.defaults;

/**
 * 78legacy INTRO-NIEUW/16 (Character Creator v3.1, goedgekeurd door de eigenaar 11-12): extra huidkleuren.
 * De cache heeft 12 huidkleuren (palet-slot 4, index 0-11). Deze lijst komt er VANAF INDEX 12 achter, in deze volgorde
 * (bron: register/bugs/INTRO-NIEUW-notities/ONTWERP-V31-GOEDGEKEURD/skins_v3.py SKINS). De server heeft dezelfde vaste
 * index-tabel (SkinColours.kt): index = 12 + positie in deze lijst. Volgorde NOOIT wijzigen, alleen achteraan toevoegen.
 * Per bronkleur van de huid krijgt het doel dezelfde tint/verzadiging; de lichtheid schaalt mee met de bron
 * (lichtste bron = l, de schaduwbron = l * bronL / lichtsteBronL, zoals de 12 gewone huidkleuren: 70/60 = 0.86).
 */
public final class SkinColours78 {

    /** palet-slot van de huid in GraphicsDefaults code 7 */
    public static final int SKIN_SLOT = 4;

    /** eerste nieuwe index (na de 12 huidkleuren van de cache) */
    public static final int FIRST_INDEX = 12;

    /** HSL16 (tint 0-63, verzadiging 0-7, lichtheid 0-127) */
    public static final int[][] HSL = {
        // 78 Member (10): index 12-21
        {56, 7, 80},  // Toxic Pink
        {20, 7, 62},  // Toxic Green
        {11, 7, 76},  // Toxic Yellow
        {40, 7, 64},  // Electric Blue
        {48, 7, 48},  // Void
        {30, 7, 64},  // Aqua Spirit
        {7, 6, 60},   // Royal Gold
        {36, 1, 120}, // Ghost
        {2, 7, 52},   // Hellfire
        {42, 6, 30},  // Midnight
        // vrij te spelen (6): index 22-27
        {62, 7, 34},  // Deadman Crimson
        {23, 4, 88},  // Revenant
        {15, 5, 44},  // Goblin
        {38, 2, 58},  // Troll Stone
        {34, 6, 98},  // Frost Giant
        {45, 2, 14},  // Shadow
        // gratis (2): index 28-29
        {46, 5, 88},  // Periwinkle
        {59, 6, 104}, // Bubblegum
        // kandidaten (8, nog niet gekozen door de eigenaar): index 30-37
        {18, 3, 56},  // Zombie
        {16, 7, 94},  // Radioactive
        {63, 7, 66},  // Cherry Bomb
        {5, 7, 72},   // Pumpkin
        {44, 7, 54},  // Ultraviolet
        {52, 7, 22},  // Abyss
        {1, 6, 88},   // Coral
        {28, 5, 34},  // Swamp
    };

    private SkinColours78() {
    }

    public static int hsl16(int h, int s, int l) {
        return (h & 63) << 10 | (s & 7) << 7 | (l & 127);
    }

    /** Breidt de huidtabel uit (recol_s/recol_d uit code 7). Veilig bij een afwijkende cache: doet dan niets. */
    public static void extend(short[][] recolS, short[][][] recolD) {
        if (recolS == null || recolD == null || recolS.length <= SKIN_SLOT || recolD.length <= SKIN_SLOT) {
            return;
        }
        short[] sources = recolS[SKIN_SLOT];
        short[][] targets = recolD[SKIN_SLOT];
        if (sources == null || targets == null) {
            return;
        }
        int maxL = 0;
        for (int j = 0; j < sources.length && j < targets.length; j++) {
            if (sources[j] != -1 && targets[j] != null && targets[j].length > 0) {
                maxL = Math.max(maxL, sources[j] & 127);
            }
        }
        if (maxL == 0) {
            return;
        }
        for (int j = 0; j < sources.length && j < targets.length; j++) {
            short[] old = targets[j];
            if (sources[j] == -1 || old == null || old.length == 0 || old.length > FIRST_INDEX) {
                continue;
            }
            short[] grown = new short[FIRST_INDEX + HSL.length];
            for (int i = 0; i < FIRST_INDEX; i++) {
                grown[i] = old[Math.min(i, old.length - 1)];
            }
            int srcL = sources[j] & 127;
            for (int k = 0; k < HSL.length; k++) {
                int l = (int) Math.round(HSL[k][2] * (double) srcL / maxL);
                l = Math.max(1, Math.min(126, l));
                grown[FIRST_INDEX + k] = (short) hsl16(HSL[k][0], HSL[k][1], l);
            }
            targets[j] = grown;
        }
    }
}

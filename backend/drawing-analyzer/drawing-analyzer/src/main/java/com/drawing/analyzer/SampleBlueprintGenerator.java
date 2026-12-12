package com.drawing.analyzer;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

public class SampleBlueprintGenerator {

    public static void main(String[] args) throws Exception {
        File outDir = new File("samples");
        outDir.mkdirs();

        generateBlueprint(new File(outDir, "rev_a.png"), false);
        generateBlueprint(new File(outDir, "rev_b.png"), true);

        System.out.println("Generated samples/rev_a.png and samples/rev_b.png");
    }

    private static void generateBlueprint(File outputFile, boolean isRevB) throws Exception {
        int w = 1600, h = 1100;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();

        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // White background & outer border
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(3));
        g.drawRect(30, 30, w - 60, h - 60);

        // --- 1. MECHANICAL PART SCHEMATIC (Left Side) ---
        g.setFont(new Font("SansSerif", Font.BOLD, 20));
        g.drawString("MAIN VIEW - MOUNTING BRACKET ASSEMBLY", 80, 90);

        // Outer bracket plate
        g.setStroke(new BasicStroke(3));
        g.drawRect(160, 220, 680, 420);

        // Center bore cutout
        g.drawOval(420, 350, 160, 160);
        g.setStroke(new BasicStroke(1.5f));
        g.drawLine(390, 430, 610, 430); // centerlines
        g.drawLine(500, 320, 500, 540);

        // 4 Corner Bolt Holes (present in Rev A & Rev B)
        int[][] cornerHoles = {{220, 280}, {780, 280}, {220, 580}, {780, 580}};
        g.setStroke(new BasicStroke(2.5f));
        for (int[] hole : cornerHoles) {
            g.drawOval(hole[0] - 20, hole[1] - 20, 40, 40);
        }

        // Rev B Geometric Additions: 2 Extra Center Bolt Holes + Reinforcement Rib
        if (isRevB) {
            g.drawOval(500 - 20, 280 - 20, 40, 40);
            g.drawOval(500 - 20, 580 - 20, 40, 40);

            // Added Reinforcement Rib
            g.setColor(new Color(230, 240, 255));
            g.fillRect(650, 330, 45, 200);
            g.setColor(Color.BLACK);
            g.drawRect(650, 330, 45, 200);
            g.setFont(new Font("SansSerif", Font.BOLD, 14));
            g.drawString("ITEM 4: RIB", 630, 550);
        }

        // --- 2. DIMENSIONS & TOLERANCE CALLOUTS ---
        g.setStroke(new BasicStroke(1.5f));
        g.setFont(new Font("SansSerif", Font.PLAIN, 16));

        // Width dimension (bottom)
        g.drawLine(160, 680, 840, 680);
        g.drawLine(160, 650, 160, 695);
        g.drawLine(840, 650, 840, 695);
        g.drawString("180.0 +/- 0.2 mm", 435, 705);

        // Bore dimension (center)
        g.drawLine(560, 370, 640, 200);
        g.drawLine(640, 200, 810, 200);
        g.drawString("DIA 50.0 +/- 0.05 mm", 645, 192);

        // Bolt hole tolerance callout (changes in Rev B)
        g.drawLine(220, 260, 260, 170);
        g.drawLine(260, 170, 500, 170);
        String holeCallout = isRevB ? "6X DIA 12.0 +/- 0.05 mm" : "4X DIA 10.0 +/- 0.1 mm";
        g.drawString(holeCallout, 265, 162);

        // Manufacturing Notes (bottom-left)
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString("MANUFACTURING NOTES:", 80, 820);
        g.setFont(new Font("SansSerif", Font.PLAIN, 15));
        g.drawString("1. DEBURR ALL SHARP EDGES 0.5 mm MAX", 80, 850);
        g.drawString("2. SURFACE FINISH: Ra 1.6 um UNLESS SPECIFIED", 80, 878);
        if (isRevB) {
            g.drawString("3. PASSIVATE PER ASTM A967 AFTER MACHINING", 80, 906);
        }

        // --- 3. BILL OF MATERIALS (Top-Right) ---
        int bx = 1020, by = 60, rowH = 38;
        int[] colW = {60, 210, 70, 180}; // Total 520
        String[][] rows = isRevB ? new String[][]{
                {"ITEM", "PART NAME", "QTY", "MATERIAL"},
                {"1", "Mounting Plate", "1", "SS-304"},
                {"2", "M6 Hex Bolt", "6", "Steel 8.8"},
                {"3", "Rubber Gasket", "2", "EPDM"},
                {"4", "Reinforcement Rib", "2", "SS-304"}
        } : new String[][]{
                {"ITEM", "PART NAME", "QTY", "MATERIAL"},
                {"1", "Mounting Plate", "1", "AL-6061-T6"},
                {"2", "M6 Hex Bolt", "4", "Steel 8.8"},
                {"3", "Rubber Gasket", "2", "EPDM"}
        };

        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString("BILL OF MATERIALS (BOM)", bx, by - 10);

        for (int r = 0; r < rows.length; r++) {
            int cy = by + r * rowH;
            if (r == 0) {
                g.setColor(new Color(220, 225, 235));
                g.fillRect(bx, cy, 520, rowH);
                g.setColor(Color.BLACK);
            }
            g.setFont(new Font("SansSerif", r == 0 ? Font.BOLD : Font.PLAIN, 14));
            int cx = bx;
            for (int c = 0; c < colW.length; c++) {
                g.drawRect(cx, cy, colW[c], rowH);
                g.drawString(rows[r][c], cx + 8, cy + 24);
                cx += colW[c];
            }
        }

        // --- 4. TITLE BLOCK (Bottom-Right) ---
        int tx = 1020, ty = 790, tw = 520, th = 250;
        g.setStroke(new BasicStroke(2.5f));
        g.drawRect(tx, ty, tw, th);
        g.setStroke(new BasicStroke(1.5f));

        String[][] meta = {
                {"PART NUMBER:", "BRK-402-ASM"},
                {"REVISION:", isRevB ? "Rev B" : "Rev A"},
                {"MATERIAL:", isRevB ? "SS-304 Stainless" : "AL-6061-T6 Aluminum"},
                {"SCALE:", "1:2"},
                {"UNITS:", "mm"},
                {"AUTHOR / DATE:", "A. Sharma / 2026-12-12"}
        };

        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString("TITLE BLOCK", tx + 10, ty - 10);

        int mRowH = th / meta.length;
        for (int i = 0; i < meta.length; i++) {
            int my = ty + i * mRowH;
            g.drawLine(tx, my, tx + tw, my);
            g.drawLine(tx + 170, my, tx + 170, my + mRowH);
            g.setFont(new Font("SansSerif", Font.BOLD, 14));
            g.drawString(meta[i][0], tx + 10, my + 26);
            g.setFont(new Font("SansSerif", Font.PLAIN, 14));
            g.drawString(meta[i][1], tx + 180, my + 26);
        }

        g.dispose();
        ImageIO.write(img, "png", outputFile);
    }
}
package com.ninamc;

import com.ninamc.core.FacialExpression;
import com.ninamc.core.FacialExpression.Gaze;

/** Paints only the front 32 x 32 pixels of a Nina wardrobe head. */
final class WardrobeFace {
    private WardrobeFace() {
    }

    interface Pixels {
        int get(int x, int y);
        void set(int x, int y, int argb);
    }

    static void paint(Pixels face, String id, FacialExpression expression, Gaze gaze) {
        WardrobeLook.Baby baby = WardrobeLook.Baby.find(id);
        WardrobeLook look = WardrobeLook.decode(id);
        if (baby == null && look == null) {
            return;
        }

        if (baby != null) {
            int iris = switch (baby) {
                case CURL, RAINBOW_CROWN -> 0xff316e74;
                case BLOND -> 0xffa17a44;
                default -> 0xff76503c;
            };
            if (baby == WardrobeLook.Baby.BLOND) {
                // The original blond skin has closed eyes. Give it open, movable eyes.
                int skin = face.get(16, 24);
                rectangle(face, 5, 15, 13, 21, skin);
                rectangle(face, 19, 15, 27, 21, skin);
                rectangle(face, 6, 14, 12, 15, 0xff6d4032);
                rectangle(face, 20, 14, 26, 15, 0xff6d4032);
            }
            Eye left = baby == WardrobeLook.Baby.SIDE_PART ? new Eye(5, 15, 12, 21) : new Eye(5, 15, 13, 21);
            Eye right = baby == WardrobeLook.Baby.SIDE_PART ? new Eye(18, 15, 25, 21)
                : new Eye(19, 15, 27, 21);
            eyes(face, left, right, 0xfffff0dc, iris, 0xff392c2b, gaze);
            mouth(face, 25, 0xffa64b47, expression, true);
            if (expression == FacialExpression.SAD) {
                tear(face, 8, 21);
                tear(face, 24, 21);
            }
        } else if (!WardrobeLook.isCustom(id)) {
            boolean female = look.body() == 1;
            if (female) {
                // The last pixel of the original left eye is offset one pixel.
                face.set(14, 19, face.get(15, 19));
                eyes(face, new Eye(7, 15, 14, 20), new Eye(19, 15, 26, 20),
                    0xfff7e4d6, 0xff684533, 0xff3a2529, gaze);
            } else {
                eyes(face, new Eye(6, 17, 13, 24), new Eye(19, 17, 26, 24),
                    0xfff0dece, 0xff664333, 0xff32231d, gaze);
            }
            mouth(face, 26, female ? 0xffa85752 : 0xffa06e56, expression, false);
        } else {
            int y = switch (look.face()) {
                case 1 -> 14;
                case 3 -> 16;
                default -> 15;
            };
            int iris = switch (look.face()) {
                case 1 -> 0xff496d7d;
                case 2 -> 0xff76503a;
                case 3 -> 0xff6b693d;
                default -> 0xff513832;
            };
            int bottom = look.face() == 3 ? 19 : 20;
            eyes(face, new Eye(6, y, 13, bottom), new Eye(18, y, 25, bottom),
                0xfff8eada, iris, 0xff2b252b, gaze);
            mouth(face, 25, 0xff925343, expression, false);
        }
    }

    private record Eye(int left, int top, int right, int bottom) {
    }

    private static void eyes(Pixels face, Eye left, Eye right, int white, int iris, int pupil, Gaze gaze) {
        eye(face, left, white, iris, pupil, gaze);
        eye(face, right, white, iris, pupil, gaze);
    }

    private static void eye(Pixels face, Eye eye, int white, int iris, int pupil, Gaze gaze) {
        rectangle(face, eye.left, eye.top, eye.right, eye.bottom, white);
        int irisWidth = 3;
        int position = eye.left + (eye.right - eye.left - irisWidth) / 2 + gaze.direction();
        position = Math.clamp(position, eye.left, eye.right - irisWidth);
        rectangle(face, position, eye.top, position + irisWidth, eye.bottom, iris);
        rectangle(face, position + 1, eye.top + 1, position + 3, eye.bottom, pupil);
        face.set(position, eye.top + 1, 0xfffff8e8);
        if (eye.bottom - eye.top > 4) {
            face.set(position, eye.top + 2, 0xfffff8e8);
        }
    }

    private static void mouth(Pixels face, int top, int color, FacialExpression expression, boolean baby) {
        // Preserve the skin's original row shading and do not paint the nose, cheeks or hair.
        for (int y = top; y < 30; y++) {
            int skin = face.get(10, y);
            rectangle(face, 11, y, 23, y + 1, skin);
        }
        int center = 16;
        switch (expression) {
            case NORMAL -> rectangle(face, center - 2, 27, center + 3, 28, color);
            case HAPPY -> {
                rectangle(face, center - 5, 26, center - 3, 28, color);
                rectangle(face, center + 4, 26, center + 6, 28, color);
                rectangle(face, center - 4, 27, center + 5, 29, color);
                rectangle(face, center - 2, 29, center + 3, 30, color);
                if (baby) {
                    rectangle(face, center - 1, 27, center + 2, 28, 0xfffff5de);
                }
            }
            case SAD -> {
                rectangle(face, center - 2, 26, center + 3, 27, color);
                rectangle(face, center - 4, 27, center + 5, 28, color);
                rectangle(face, center - 5, 28, center - 3, 29, color);
                rectangle(face, center + 4, 28, center + 6, 29, color);
            }
        }
    }

    private static void tear(Pixels face, int x, int y) {
        rectangle(face, x, y, x + 1, y + 3, 0xff79c5df);
        face.set(x + 1, y + 2, 0xffa1e3ef);
    }

    private static void rectangle(Pixels face, int x1, int y1, int x2, int y2, int color) {
        for (int y = y1; y < y2; y++) {
            for (int x = x1; x < x2; x++) {
                face.set(x, y, color);
            }
        }
    }
}

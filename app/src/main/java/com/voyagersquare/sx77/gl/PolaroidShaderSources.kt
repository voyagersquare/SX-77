package com.voyagersquare.sx77.gl

/**
 * Unified GLSL shaders for SX-77's Polaroid SX-70 integral instant film emulation engine:
 * 1. Live 1:1 square viewfinder (GL_OES_EGL_image_external -> real-time 60fps preview)
 * 2. Linear 16-bit Bayer RAW demosaic pass (GL_R16UI -> floating-point linear sRGB)
 * 3. Full-resolution 1:1 still Polaroid development pass with:
 *    - True Polaroid plastic-lens low-pass Gaussian disc optics strictly inside the 79x79mm photo
 *      (melts fine digital micro-detail smoothly even at 110% zoom, gently softer at edges,
 *      with ZERO unblurred sharp leak — NEVER applied to the crisp Polaroid plastic frame)
 *    - Dreamy Orton-style highlight bloom & Polaroid TZ Artistic split-tone color science
 *    - Authentic randomized Polaroid TZ Artistic chemical artifacts at ~60% tasteful intensity:
 *      3-pod vertical spread bands, double-rim yellow-gold + deep emerald chemical edge,
 *      ragged translucent mylar seal notches, milky-pink emulsion blister patches, and
 *      cloudy emerald-olive corner dye pooling.
 */
object PolaroidShaderSources {

    private const val SHARED_POLAROID_CORE_GLSL = """
        uniform float uIsColor;
        uniform vec3 uSpectralWeights;
        uniform float uExposureScale;
        uniform float uToeStrength;
        uniform float uContrast;
        uniform float uPivot;
        uniform float uShoulderRollOff;
        uniform float uBlackFloor;
        uniform float uWhitePoint;
        uniform float uDiffusionSoftness;
        uniform float uMottleStrength;
        uniform float uMottleDensityCells;
        uniform float uColorMottleChroma;
        uniform float uBloomStrength;
        uniform float uBloomThreshold;
        uniform vec3 uHalationTint;
        uniform float uVignetteStrength;
        uniform mat3 uColorMatrix;
        uniform vec3 uChannelGamma;
        uniform float uSaturation;
        uniform float uWarmYellowShift;
        uniform float uCyanSkyBias;
        uniform float uRedPopBoost;
        uniform vec3 uShadowTint;
        uniform vec3 uMidtoneTint;
        uniform vec3 uPaperTint;
        // Per-shot organic Polaroid chemistry drift & artifact uniforms
        uniform float uYellowGreenDrift;
        uniform float uShadowLiftDrift;
        uniform float uHighlightCreamDrift;
        uniform float uEdgeBleedStrength;
        uniform float uEdgeSealStrength;
        uniform float uPodBandStrength;
        uniform float uPodBandSign;
        uniform float uRollerLineStrength;
        uniform float uRollerLineY;
        uniform float uMicroSpeckleStrength;
        uniform float uArtifactMode;
        uniform float uArtifactCorner;
        uniform float uArtifactScale;
        uniform float uRedOrangeWashStrength;
        uniform float uRedOrangeWashCoverage;
        uniform float uRedOrangeWashAngle;
        uniform float uRedOrangeWashHueMix;
        uniform float uGrainSeed;
        uniform vec2 uOutputAspect;

        float hash12(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = hash12(i + vec2(0.0, 0.0));
            float b = hash12(i + vec2(1.0, 0.0));
            float c = hash12(i + vec2(0.0, 1.0));
            float d = hash12(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float fbm2(vec2 p) {
            float v = 0.0;
            v += valueNoise(p) * 0.58;
            v += valueNoise(p * 2.13 + vec2(17.3, 9.1)) * 0.28;
            v += valueNoise(p * 4.37 + vec2(41.7, 23.5)) * 0.14;
            return v;
        }

        // Smooth Polaroid integral dye-diffusion micro-mottle (zero harsh 35mm silver grit)
        vec3 polaroidMottle(vec2 uv, vec3 rgb) {
            if (uMottleStrength <= 0.001) return vec3(0.0);
            vec2 coord = uv * uOutputAspect * uMottleDensityCells;
            vec2 shift = vec2(uGrainSeed * 13.7, uGrainSeed * 29.3);
            float baseL = (valueNoise(coord + shift) + valueNoise(coord * 0.45 + shift * 0.6 + vec2(31.1, 17.9))) - 1.0;
            float rN = valueNoise(coord * 0.72 + shift + vec2(11.3, 47.2)) * 2.0 - 1.0;
            float gN = valueNoise(coord * 0.72 + shift + vec2(63.7, 19.4)) * 2.0 - 1.0;
            float bN = valueNoise(coord * 0.72 + shift + vec2(27.9, 83.1)) * 2.0 - 1.0;
            float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
            float env = (0.45 + 0.55 * smoothstep(0.04, 0.35, luma)) * (1.0 - 0.55 * smoothstep(0.82, 0.99, luma));
            return mix(vec3(baseL), vec3(rN, gN, bN), uColorMottleChroma) * uMottleStrength * env;
        }

        float applyPolaroidToneCurve(float linearVal, float effBlackFloor, float effContrast) {
            float exposed = max(linearVal * uExposureScale, 0.0);
            float shouldered = (exposed / (1.0 + exposed * uShoulderRollOff)) * (1.0 + uShoulderRollOff);
            float safeVal = clamp(shouldered, 0.0, 1.0);

            float perceptual = pow(safeVal, 1.0 / 2.2);
            float toeShaped = pow(perceptual, 1.0 + uToeStrength * (1.0 - perceptual));

            float centered = toeShaped - uPivot;
            float sCurve;
            if (centered >= 0.0) {
                float upperRange = max(1.0 - uPivot, 0.001);
                float norm = clamp(centered / upperRange, 0.0, 1.0);
                sCurve = uPivot + upperRange * (1.0 - pow(1.0 - norm, effContrast));
            } else {
                float lowerRange = max(uPivot, 0.001);
                float norm = clamp(-centered / lowerRange, 0.0, 1.0);
                sCurve = uPivot - lowerRange * (1.0 - pow(1.0 - norm, effContrast));
            }
            return clamp(effBlackFloor + (uWhitePoint - effBlackFloor) * clamp(sCurve, 0.0, 1.0), 0.0, 1.0);
        }

        float applyPolaroidVignette(vec2 frameUv) {
            vec2 d = (frameUv - 0.5) * 2.0;
            float r2 = dot(d, d);
            return clamp(1.0 - uVignetteStrength * r2 * 0.46, 0.66, 1.0);
        }

        // Authentic Polaroid TZ Artistic / SX-70 / B&W 600 chemical artifacts calibrated to ~60% tasteful intensity
        // Note: in Android Bitmap glReadPixels output, uv.y=0 is TOP and uv.y=1 is BOTTOM.
        vec3 applyPolaroidChemicalArtifacts(vec3 col, vec2 uv) {
            bool isMono = (uIsColor < 0.5);
            float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));

            // 1. 3-Pod Vertical Reagent Spread Bands (real Polaroid packs have 3 pods across x=0.33 & x=0.67)
            if (uPodBandStrength > 0.01) {
                float jitter1 = (fract(uGrainSeed * 0.13) - 0.5) * 0.05;
                float jitter2 = (fract(uGrainSeed * 0.29) - 0.5) * 0.05;
                float seamL = 0.33 + jitter1;
                float seamR = 0.68 + jitter2;
                float seamWarp = (fbm2(vec2(uv.x * 3.0, uv.y * 5.0 + uGrainSeed * 1.9)) - 0.5) * 0.014;
                float centerPod = smoothstep(seamL - 0.022, seamL + 0.022, uv.x + seamWarp) *
                    (1.0 - smoothstep(seamR - 0.022, seamR + 0.022, uv.x + seamWarp));
                float podDelta = (centerPod - 0.5) * 2.0 * uPodBandSign * uPodBandStrength;
                if (isMono) {
                    col += vec3(podDelta * 0.055);
                } else {
                    col += vec3(podDelta * 0.045, podDelta * 0.068, podDelta * 0.088);
                }
                float seamGlow = (exp(-pow((uv.x + seamWarp - seamL) / 0.016, 2.0)) +
                    exp(-pow((uv.x + seamWarp - seamR) / 0.016, 2.0))) * uPodBandStrength;
                col += (isMono ? vec3(0.032) : vec3(0.03, 0.04, 0.03)) * seamGlow;
            }

            // 2. Perimeter Chemical Border (double-rim gold/emerald for color; soft dark charcoal/silver for B&W)
            if (uEdgeBleedStrength > 0.01) {
                float edgeWarp = fbm2(uv * 6.5 + vec2(uGrainSeed * 1.7, uGrainSeed * 2.9));
                float sideMask = 1.0 - smoothstep(0.0, 0.042 + edgeWarp * 0.024, edgeDist);
                float outerRim = (1.0 - smoothstep(0.002, 0.015 + edgeWarp * 0.011, edgeDist)) * uEdgeBleedStrength;
                float innerBand = smoothstep(0.004, 0.016, edgeDist) * sideMask * uEdgeBleedStrength;

                if (isMono) {
                    vec3 darkCharcoal = vec3(0.11, 0.11, 0.11);
                    vec3 silverRim = vec3(0.84, 0.83, 0.80);
                    col = mix(col, mix(col * 0.68, darkCharcoal, 0.50), clamp(innerBand * 0.36, 0.0, 0.36));
                    col = mix(col, mix(col * 1.08, silverRim, 0.55), clamp(outerRim * 0.24, 0.0, 0.24));
                } else {
                    vec3 darkEmerald = vec3(0.07, 0.21, 0.13);
                    vec3 sulfurGold = vec3(0.84, 0.78, 0.20);
                    col = mix(col, mix(col * 0.58, darkEmerald, 0.62), clamp(innerBand * 0.52, 0.0, 0.52));
                    col = mix(col, mix(col * 1.15, sulfurGold, 0.78), clamp(outerRim * 0.58, 0.0, 0.58));
                }
            }

            // 3. Ragged Translucent Top & Bottom Mylar Seal Edge
            if (uEdgeSealStrength > 0.01) {
                float tbDist = min(uv.y, 1.0 - uv.y);
                float wave1 = fbm2(vec2(uv.x * 14.0 + uGrainSeed * 3.3, uv.y * 12.0));
                float wave2 = valueNoise(vec2(uv.x * 38.0 + uGrainSeed * 7.1, uv.y * 28.0));
                float sealDepth = 0.012 + wave1 * 0.024 * (0.45 + 0.55 * wave2);
                float sealMask = (1.0 - smoothstep(sealDepth * 0.45, sealDepth, tbDist)) * uEdgeSealStrength;
                vec3 icyCrystal = isMono ? vec3(0.88, 0.87, 0.85) : vec3(0.82, 0.88, 0.85);
                vec3 darkSeal = isMono ? vec3(0.09, 0.09, 0.09) : vec3(0.06, 0.16, 0.12);
                vec3 sealColor = mix(darkSeal, icyCrystal, smoothstep(0.36, 0.68, wave1 * 0.6 + wave2 * 0.4));
                col = mix(col, sealColor, clamp(sealMask * 0.62, 0.0, 0.62));
            }

            // 4. Faint horizontal developer-roller pressure line
            if (uRollerLineStrength > 0.01) {
                float dy = abs(uv.y - uRollerLineY);
                float lineMask = exp(-dy * dy / (0.0026 * 0.0026)) * uRollerLineStrength;
                float streakVar = 0.72 + 0.55 * valueNoise(vec2(uv.x * 20.0 + uGrainSeed * 2.3, uRollerLineY * 17.0));
                vec3 streakAdd = isMono ? vec3(0.075, 0.075, 0.072) : vec3(0.08, 0.09, 0.06);
                col = mix(col, col + streakAdd, clamp(lineMask * streakVar * 0.65, 0.0, 0.14));
            }

            // 5. Sparse pinpoint white emulsion micro-speckles & tiny dust motes
            if (uMicroSpeckleStrength > 0.01) {
                vec2 cell = floor(uv * 175.0);
                vec2 f = fract(uv * 175.0) - 0.5;
                float rnd = hash12(cell + vec2(uGrainSeed * 7.3, uGrainSeed * 11.9));
                if (rnd > 0.9960 - uMicroSpeckleStrength * 0.0024) {
                    float d = length(f);
                    float speck = (1.0 - smoothstep(0.08, 0.34, d)) * uMicroSpeckleStrength;
                    vec3 speckCol = isMono ? vec3(0.92, 0.91, 0.89) : vec3(0.90, 0.89, 0.81);
                    col = mix(col, speckCol, clamp(speck * 0.70, 0.0, 0.60));
                }
            }

            // Corner coordinates in final upright image space (0=TL, 1=TR, 2=BL, 3=BR)
            vec2 cornerPos = vec2(0.0, 0.0);
            if (uArtifactCorner > 0.5 && uArtifactCorner < 1.5) cornerPos = vec2(1.0, 0.0);
            else if (uArtifactCorner >= 1.5 && uArtifactCorner < 2.5) cornerPos = vec2(0.0, 1.0);
            else if (uArtifactCorner >= 2.5) cornerPos = vec2(1.0, 1.0);

            // Mode 2: Feathered crystalline white reagent spread ("snowflake / dendritic branches")
            if (uArtifactMode > 1.5 && uArtifactMode < 2.5 && uArtifactScale > 0.01) {
                vec2 rel = uv - cornerPos;
                float r = length(rel);
                float ang = atan(rel.y, rel.x);
                float branchNoise = fbm2(vec2(ang * 9.0 + uGrainSeed * 4.3, r * 26.0));
                float fineVein = valueNoise(vec2(ang * 28.0 + uGrainSeed * 9.1, r * 55.0));
                float radius = uArtifactScale * (0.65 + 0.55 * branchNoise);
                float bodyMask = 1.0 - smoothstep(radius * 0.52, radius, r);
                float veinPattern = smoothstep(0.40, 0.75, fineVein * 0.65 + branchNoise * 0.45);
                float feather = bodyMask * (0.36 + 0.64 * veinPattern);
                vec3 crystalColor = isMono
                    ? mix(vec3(0.72, 0.72, 0.71), vec3(0.91, 0.90, 0.88), veinPattern)
                    : mix(vec3(0.75, 0.71, 0.69), vec3(0.90, 0.88, 0.79), veinPattern);
                col = mix(col, crystalColor, clamp(feather * 0.74, 0.0, 0.74));
            }

            // Mode 3: Unspread reagent corner flap with frosty white crystalline rim
            if (uArtifactMode > 2.5 && uArtifactMode < 3.5 && uArtifactScale > 0.01) {
                vec2 rel = (uv - cornerPos) * vec2(1.0, 1.25);
                float r = length(rel);
                float edgeWarp = (fbm2(uv * 16.0 + vec2(uGrainSeed * 6.1, 3.7)) - 0.5) * 0.022;
                float cutoff = uArtifactScale * 0.75 + edgeWarp;
                float darkFlap = 1.0 - smoothstep(cutoff - 0.006, cutoff, r);
                float rimMask = smoothstep(cutoff - 0.012, cutoff - 0.002, r) *
                    (1.0 - smoothstep(cutoff, cutoff + 0.013, r));
                float rimTooth = smoothstep(0.32, 0.76, valueNoise(uv * 95.0 + vec2(uGrainSeed * 5.1, 2.3)));
                // Real Polaroid B&W 600 unspread corner has a signature matte slate-grey flap
                vec3 unspreadFlap = isMono ? vec3(0.42, 0.45, 0.43) : vec3(0.24, 0.19, 0.16);
                vec3 rimCol = isMono ? vec3(0.88, 0.88, 0.86) : vec3(0.86, 0.84, 0.77);
                col = mix(col, unspreadFlap, clamp(darkFlap * 0.88, 0.0, 0.88));
                col = mix(col, rimCol, clamp(rimMask * (0.55 + 0.45 * rimTooth) * 0.78, 0.0, 0.78));
            }

            // Mode 4: Bottom opacification light-leak flames rising cleanly from bottom edge
            if (uArtifactMode > 3.5 && uArtifactMode < 4.5 && uArtifactScale > 0.01) {
                float distFromBottom = 1.0 - uv.y;
                float bottomMask = 1.0 - smoothstep(0.0, uArtifactScale * 1.15, distFromBottom);
                float flameWave = fbm2(vec2(uv.x * 10.0 + uGrainSeed * 3.7, distFromBottom * 4.5));
                float flame = bottomMask * smoothstep(0.40, 0.80, flameWave);
                vec3 flameColor = isMono ? vec3(0.90, 0.89, 0.87) : vec3(0.85, 0.85, 0.78);
                col = mix(col, flameColor, clamp(flame * 0.48, 0.0, 0.48));
            }

            // Mode 5: Organic Emulsion Blister Patches & Frosted Sand Grain (~60%)
            if (uArtifactMode > 4.5 && uArtifactMode < 5.5 && uArtifactScale > 0.01) {
                vec2 rel = (uv - cornerPos) * vec2(0.85, 1.15);
                float r = length(rel);
                float blotch = fbm2(uv * 9.5 + vec2(uGrainSeed * 3.1, uGrainSeed * 5.3));
                float detail = fbm2(uv * 28.0 + vec2(uGrainSeed * 8.7, uGrainSeed * 2.1));
                float grainSand = valueNoise(uv * 165.0 + vec2(uGrainSeed * 11.1, 4.9));
                float zone = 1.0 - smoothstep(uArtifactScale * 0.65, uArtifactScale * 2.15, r);
                float patchMask = zone * smoothstep(0.48, 0.72, blotch * 0.65 + detail * 0.35);
                float frostHalo = zone * smoothstep(0.32, 0.62, blotch) * (0.5 + 0.5 * grainSand);
                vec3 blisterCol = isMono
                    ? mix(vec3(0.74, 0.74, 0.73), vec3(0.85, 0.84, 0.82), smoothstep(0.4, 0.75, detail))
                    : mix(vec3(0.76, 0.75, 0.74), vec3(0.84, 0.74, 0.73), smoothstep(0.4, 0.75, detail));
                vec3 frostedSand = isMono ? vec3(0.82, 0.81, 0.79) : vec3(0.82, 0.80, 0.70);
                col = mix(col, mix(col, frostedSand, 0.42), clamp(frostHalo * 0.48, 0.0, 0.48));
                col = mix(col, blisterCol, clamp(patchMask * 0.60, 0.0, 0.60));
            }

            // Mode 6: Cloudy Corner Reagent Pooling + Corner Dark Seal Blotch (~60%)
            if (uArtifactMode > 5.5 && uArtifactScale > 0.01) {
                vec2 rel = (uv - cornerPos) * vec2(0.90, 1.15);
                float r = length(rel);
                float cloud = fbm2(uv * 7.5 + vec2(uGrainSeed * 2.7, uGrainSeed * 6.3));
                float fine = fbm2(uv * 24.0 + vec2(uGrainSeed * 9.3, 1.7));
                float poolZone = 1.0 - smoothstep(uArtifactScale * 0.45, uArtifactScale * 2.35, r);
                float poolMask = poolZone * smoothstep(0.36, 0.74, cloud * 0.75 + fine * 0.25);
                vec3 poolCol = isMono
                    ? mix(vec3(0.18, 0.18, 0.18), vec3(0.34, 0.33, 0.32), smoothstep(0.42, 0.76, fine))
                    : mix(vec3(0.16, 0.36, 0.20), vec3(0.46, 0.52, 0.18), smoothstep(0.42, 0.76, fine));
                col = mix(col, mix(col * 0.72, poolCol, 0.65), clamp(poolMask * 0.56, 0.0, 0.56));
                float tipMask = (1.0 - smoothstep(uArtifactScale * 0.16, uArtifactScale * 0.42 + (fine - 0.5) * 0.04, r));
                vec3 tipCol = isMono ? vec3(0.08, 0.08, 0.08) : vec3(0.05, 0.10, 0.14);
                col = mix(col, tipCol, clamp(tipMask * 0.62, 0.0, 0.62));
            }

            return clamp(col, 0.0, 1.0);
        }

        vec3 developPolaroidEmulsion(vec3 linearRgb, vec2 frameUv) {
            float yg = uYellowGreenDrift;
            float lift = uShadowLiftDrift;

            // Monochrome Polaroid B&W instant film branch (e.g. Polaroid Originals B&W 600, ISO 640)
            if (uIsColor < 0.5) {
                float monoLinear = max(dot(linearRgb, uSpectralWeights), 0.0);
                float effBlackFloor = clamp(uBlackFloor + lift, 0.02, 0.22);
                float effContrast = clamp(uContrast - lift * 2.2, 0.90, 1.65);
                float tone = applyPolaroidToneCurve(monoLinear, effBlackFloor, effContrast);

                // Subtle silver-gelatin <-> warm vintage sepia-ivory paper tone drift per shot
                float shadowWeight = pow(1.0 - clamp(tone, 0.0, 1.0), 2.15);
                float midWeight = clamp(4.0 * tone * (1.0 - tone), 0.0, 1.0);
                vec3 bwShadowTint = uShadowTint + vec3(-yg * 0.006, -yg * 0.008, yg * 0.004);
                vec3 bwMidTint = uMidtoneTint + vec3(yg * 0.022, yg * 0.006, -yg * 0.026);
                vec3 bwPaperTint = uPaperTint + vec3(
                    yg * 0.018 + uHighlightCreamDrift * 0.25,
                    yg * 0.004 + uHighlightCreamDrift * 0.12,
                    -yg * 0.048 - uHighlightCreamDrift * 0.35
                );
                vec3 bwCol = vec3(tone) * bwPaperTint + bwShadowTint * shadowWeight + bwMidTint * midWeight;

                // Strictly monochrome analog silver texture + B&W chemical quirks
                bwCol += polaroidMottle(frameUv, bwCol);
                bwCol = applyPolaroidChemicalArtifacts(clamp(bwCol, 0.0, 1.0), frameUv);
                return clamp(bwCol, 0.0, 1.0);
            }

            // 1. Integral instant dye matrix + per-shot chemistry-drifted spectral gamma
            vec3 dyeRgb = max(uColorMatrix * linearRgb, vec3(0.0));
            vec3 effGamma = vec3(
                uChannelGamma.r - yg * 0.015,
                uChannelGamma.g - yg * 0.050,
                uChannelGamma.b + yg * 0.095
            );
            dyeRgb = vec3(
                pow(dyeRgb.r, effGamma.r),
                pow(dyeRgb.g, effGamma.g),
                pow(dyeRgb.b, effGamma.b)
            );

            // 2. Characteristic instant tone curve with per-shot organic lift & contrast variation
            float effBlackFloor = clamp(uBlackFloor + lift, 0.02, 0.22);
            float effContrast = clamp(uContrast - lift * 2.4, 0.82, 1.45);
            vec3 col = vec3(
                applyPolaroidToneCurve(dyeRgb.r, effBlackFloor, effContrast),
                applyPolaroidToneCurve(dyeRgb.g, effBlackFloor, effContrast),
                applyPolaroidToneCurve(dyeRgb.b, effBlackFloor, effContrast)
            );

            // 3. Hue-selective shifts: creamy mustard yellows, cerulean/petrol-teal blues, and velvety crimson reds
            float yellowMask = clamp((min(col.r, col.g) - col.b) * 1.8, 0.0, 1.0);
            col.r += yellowMask * uWarmYellowShift * 0.11;
            col.g += yellowMask * (uWarmYellowShift * 0.04 + max(0.0, yg) * 0.045);

            float luma0 = dot(col, vec3(0.299, 0.587, 0.114));
            float skyBlueMask = clamp((col.b - col.r) * 1.7, 0.0, 1.0) * smoothstep(0.20, 0.72, luma0);
            col.g += skyBlueMask * uCyanSkyBias * 0.19;
            col.r -= skyBlueMask * uCyanSkyBias * 0.06;

            if (uRedPopBoost > 0.001) {
                float redMask = clamp((col.r - max(col.g, col.b)) * 2.0, 0.0, 1.0) * smoothstep(0.12, 0.58, col.r);
                col.r += redMask * uRedPopBoost * 0.13;
                col.g -= redMask * uRedPopBoost * 0.060;
                col.b += redMask * uRedPopBoost * 0.012;
            }

            // 4. Expressive yet nostalgic instant-film saturation with gentle highlight softness
            float luma1 = dot(col, vec3(0.299, 0.587, 0.114));
            float baseSat = uSaturation * (1.0 - 0.16 * smoothstep(0.68, 0.96, luma1));
            col = mix(vec3(luma1), col, baseSat);

            // 5. Signature Polaroid TZ Artistic split-tone chemistry:
            //    petrol-teal / emerald shadows <-> yellow-green olive midtones <-> creamy vanilla highlights
            float shadowWeight = pow(1.0 - clamp(luma1, 0.0, 1.0), 2.15);
            float midWeight = clamp(4.0 * luma1 * (1.0 - luma1), 0.0, 1.0);

            vec3 effShadowTint = uShadowTint + vec3(-yg * 0.012, yg * 0.022, -yg * 0.052);
            vec3 effMidtoneTint = uMidtoneTint + vec3(yg * 0.015, yg * 0.042, -yg * 0.048);
            vec3 effPaperTint = uPaperTint + vec3(
                yg * 0.010 + uHighlightCreamDrift * 0.35,
                yg * 0.026 + uHighlightCreamDrift * 0.22,
                -yg * 0.058 - uHighlightCreamDrift * 0.55
            );

            col = col * effPaperTint + effShadowTint * shadowWeight + effMidtoneTint * midWeight;

            // 5b. Occasional localized Polaroid TZ Artistic red / reddish-orange dye-migration wash (~30%/50%/70%)
            if (uRedOrangeWashStrength > 0.01) {
                vec2 dir = vec2(cos(uRedOrangeWashAngle), sin(uRedOrangeWashAngle));
                float proj = dot(frameUv - vec2(0.5), dir);
                float cloud1 = fbm2(frameUv * 2.6 + vec2(uGrainSeed * 1.3, uGrainSeed * 2.7)) - 0.5;
                float cloud2 = fbm2(frameUv * 6.2 + vec2(uGrainSeed * 4.1, uGrainSeed * 1.9)) - 0.5;
                float field = proj + cloud1 * 0.42 + cloud2 * 0.16;
                float thresh = 0.50 - uRedOrangeWashCoverage;
                float patchMask = smoothstep(thresh - 0.18, thresh + 0.16, field);
                float w = clamp(patchMask * uRedOrangeWashStrength, 0.0, 1.0);

                float washLuma = dot(clamp(col, 0.0, 1.0), vec3(0.299, 0.587, 0.114));
                float wShadow = pow(1.0 - clamp(washLuma, 0.0, 1.0), 1.65);
                float wMid = clamp(4.0 * washLuma * (1.0 - washLuma), 0.0, 1.0);
                float hm = uRedOrangeWashHueMix; // 0 = dusty rose-red/terracotta, 1 = burnt reddish-orange/copper

                vec3 dyeTint = vec3(1.24 + 0.04 * hm, 0.66 + 0.14 * hm, 0.68 - 0.26 * hm);
                vec3 washCol = clamp(vec3(
                    col.r * 0.30 + washLuma * 0.74 * dyeTint.r + 0.090 * wShadow + 0.055 * wMid,
                    col.g * 0.20 + washLuma * 0.74 * dyeTint.g + 0.020 * wShadow + (0.025 * hm) * wMid,
                    col.b * 0.20 + washLuma * 0.74 * dyeTint.b + (0.055 - 0.040 * hm) * wShadow + (0.015 - 0.030 * hm) * wMid
                ), 0.0, 1.0);
                col = mix(col, washCol, w * 0.84);
            }

            // 6. Subtle organic dye-diffusion mottle (zero harsh 35mm grain)
            col += polaroidMottle(frameUv, col);

            // 7. Per-shot organic chemical artifacts
            col = applyPolaroidChemicalArtifacts(clamp(col, 0.0, 1.0), frameUv);
            return clamp(col, 0.0, 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 1. LIVE 1:1 VIEWFINDER SHADERS (GLSL ES 1.00 + OES_EGL_image_external)
    // -------------------------------------------------------------------------

    const val PREVIEW_VERTEX_SHADER = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        uniform mat4 uTexMatrix;
        uniform vec2 uCropScale;
        varying vec2 vTexCoord;
        varying vec2 vFrameUv;

        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vFrameUv = aTexCoord;
            vec2 centered = (aTexCoord - 0.5) * uCropScale + 0.5;
            vec4 transformed = uTexMatrix * vec4(centered, 0.0, 1.0);
            vTexCoord = transformed.xy;
        }
    """

    const val PREVIEW_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        precision highp float;

        uniform samplerExternalOES uTexture;
        uniform mat4 uTexMatrix;
        uniform vec2 uCropScale;
        uniform vec2 uTexelStep;
        varying vec2 vTexCoord;
        varying vec2 vFrameUv;
    """ + SHARED_POLAROID_CORE_GLSL + """
        vec3 sampleFrameLinearRgb(vec2 frameUv) {
            vec2 centered = (clamp(frameUv, vec2(0.0), vec2(1.0)) - 0.5) * uCropScale + 0.5;
            vec2 oesUv = (uTexMatrix * vec4(centered, 0.0, 1.0)).xy;
            vec3 srgb = clamp(texture2D(uTexture, clamp(oesUv, vec2(0.0), vec2(1.0))).rgb, 0.0, 1.0);
            return pow(srgb, vec3(2.2));
        }

        float rgbHighlightExcess(vec3 rgb, float threshold) {
            float peak = max(rgb.r, max(rgb.g, rgb.b));
            float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            return max(mix(luma, peak, 0.45) - threshold, 0.0);
        }

        void main() {
            vec2 invAspect = 1.0 / max(uOutputAspect, vec2(0.001));
            vec2 dFromCenter = (vFrameUv - 0.5) * 2.0;
            float r2 = clamp(dot(dFromCenter, dFromCenter), 0.0, 1.5);
            float edgeZone = smoothstep(0.18, 1.35, r2);

            // Subtle plastic-lens corner lateral chromatic aberration (-20% edge reduction, photo only)
            vec2 caShift = dFromCenter * (0.0009 * edgeZone) * invAspect;
            vec3 centerRgb = vec3(
                sampleFrameLinearRgb(vFrameUv + caShift).r,
                sampleFrameLinearRgb(vFrameUv).g,
                sampleFrameLinearRgb(vFrameUv - caShift).b
            );

            // Balanced Polaroid plastic-lens Gaussian disc optical blur (-20% radial edge blur)
            vec2 s1 = vec2(0.0012 + 0.0011 * edgeZone) * invAspect;
            vec2 s2 = vec2(0.0023 + 0.0021 * edgeZone) * invAspect;
            vec3 ring1 = 0.25 * (
                sampleFrameLinearRgb(vFrameUv + vec2( s1.x,  s1.y)) +
                sampleFrameLinearRgb(vFrameUv + vec2(-s1.x,  s1.y)) +
                sampleFrameLinearRgb(vFrameUv + vec2( s1.x, -s1.y)) +
                sampleFrameLinearRgb(vFrameUv + vec2(-s1.x, -s1.y))
            );
            vec3 ring2 = 0.25 * (
                sampleFrameLinearRgb(vFrameUv + vec2( s2.x,  0.0)) +
                sampleFrameLinearRgb(vFrameUv - vec2( s2.x,  0.0)) +
                sampleFrameLinearRgb(vFrameUv + vec2( 0.0,  s2.y)) +
                sampleFrameLinearRgb(vFrameUv - vec2( 0.0,  s2.y))
            );
            vec3 opticRgb = centerRgb * 0.34 + ring1 * 0.42 + ring2 * 0.24;

            // Enhanced dreamy Polaroid Orton-style wide glow & creamy highlight bloom
            vec2 bStep1 = vec2(0.0095) * invAspect;
            vec2 bStep2 = vec2(0.0220) * invAspect;
            vec3 d1 = sampleFrameLinearRgb(vFrameUv + vec2( bStep1.x,  bStep1.y));
            vec3 d2 = sampleFrameLinearRgb(vFrameUv + vec2(-bStep1.x,  bStep1.y));
            vec3 d3 = sampleFrameLinearRgb(vFrameUv + vec2( bStep1.x, -bStep1.y));
            vec3 d4 = sampleFrameLinearRgb(vFrameUv + vec2(-bStep1.x, -bStep1.y));
            vec3 d5 = sampleFrameLinearRgb(vFrameUv + vec2( bStep2.x,  0.0));
            vec3 d6 = sampleFrameLinearRgb(vFrameUv - vec2( bStep2.x,  0.0));
            vec3 d7 = sampleFrameLinearRgb(vFrameUv + vec2( 0.0,  bStep2.y));
            vec3 d8 = sampleFrameLinearRgb(vFrameUv - vec2( 0.0,  bStep2.y));

            vec3 dreamBlur = (d1 + d2 + d3 + d4) * 0.15 + (d5 + d6 + d7 + d8) * 0.10;
            float hAccum =
                (rgbHighlightExcess(d1, uBloomThreshold) + rgbHighlightExcess(d2, uBloomThreshold) +
                 rgbHighlightExcess(d3, uBloomThreshold) + rgbHighlightExcess(d4, uBloomThreshold)) * 0.15 +
                (rgbHighlightExcess(d5, uBloomThreshold) + rgbHighlightExcess(d6, uBloomThreshold) +
                 rgbHighlightExcess(d7, uBloomThreshold) + rgbHighlightExcess(d8, uBloomThreshold)) * 0.10;

            float dreamWeight = 0.18 * uDiffusionSoftness;
            vec3 dreamyRgb = mix(opticRgb, max(opticRgb, dreamBlur * 1.06), dreamWeight);
            float vig = applyPolaroidVignette(vFrameUv);
            vec3 litRgb = (dreamyRgb + uHalationTint * (hAccum * uBloomStrength)) * vig;
            gl_FragColor = vec4(developPolaroidEmulsion(litRgb, vFrameUv), 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 2. PASS 1: 16-BIT LINEAR BAYER RAW DEMOSAIC (OpenGL ES 3.0 -> RGBA16F)
    // -------------------------------------------------------------------------

    const val RAW_DEMOSAIC_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec2 aPosition;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vTexCoord;

        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vTexCoord = aTexCoord;
        }
    """

    const val RAW_DEMOSAIC_FRAGMENT_SHADER = """#version 300 es
        precision highp float;
        precision highp usampler2D;

        uniform usampler2D uRawTex;
        uniform ivec2 uRawSize;
        uniform int uCfaPattern;
        uniform vec4 uBlackLevel;
        uniform float uWhiteLevel;
        uniform vec3 uWbGains;
        uniform float uPostRawBoost;
        uniform mat3 uCamToSrgb;

        in vec2 vTexCoord;
        out vec4 fragColor;

        float fetchNorm(ivec2 p) {
            ivec2 cp = clamp(p, ivec2(0), uRawSize - ivec2(1));
            float rawVal = float(texelFetch(uRawTex, cp, 0).r);
            int subIdx = (cp.y & 1) * 2 + (cp.x & 1);
            float black = (subIdx == 0) ? uBlackLevel.x :
                          (subIdx == 1) ? uBlackLevel.y :
                          (subIdx == 2) ? uBlackLevel.z : uBlackLevel.w;
            float denom = max(uWhiteLevel - black, 1.0);
            return max((rawVal - black) / denom, 0.0);
        }

        int cfaChannel(ivec2 p) {
            int sub = (p.y & 1) * 2 + (p.x & 1);
            if (uCfaPattern == 0) return (sub == 0) ? 0 : (sub == 1) ? 1 : (sub == 2) ? 2 : 3;
            else if (uCfaPattern == 1) return (sub == 0) ? 1 : (sub == 1) ? 0 : (sub == 2) ? 3 : 2;
            else if (uCfaPattern == 2) return (sub == 0) ? 2 : (sub == 1) ? 3 : (sub == 2) ? 0 : 1;
            else return (sub == 0) ? 3 : (sub == 1) ? 2 : (sub == 2) ? 1 : 0;
        }

        void main() {
            ivec2 p = clamp(ivec2(floor(vTexCoord * vec2(uRawSize))), ivec2(0), uRawSize - ivec2(1));
            int ch = cfaChannel(p);

            float c  = fetchNorm(p);
            float l  = fetchNorm(p + ivec2(-1,  0));
            float r  = fetchNorm(p + ivec2( 1,  0));
            float t  = fetchNorm(p + ivec2( 0, -1));
            float b  = fetchNorm(p + ivec2( 0,  1));
            float tl = fetchNorm(p + ivec2(-1, -1));
            float tr = fetchNorm(p + ivec2( 1, -1));
            float bl = fetchNorm(p + ivec2(-1,  1));
            float br = fetchNorm(p + ivec2( 1,  1));

            vec3 camRgb;
            if (ch == 0) camRgb = vec3(c, 0.25 * (l + r + t + b), 0.25 * (tl + tr + bl + br));
            else if (ch == 3) camRgb = vec3(0.25 * (tl + tr + bl + br), 0.25 * (l + r + t + b), c);
            else if (ch == 1) camRgb = vec3(0.5 * (l + r), c, 0.5 * (t + b));
            else camRgb = vec3(0.5 * (t + b), c, 0.5 * (l + r));

            vec3 balanced = camRgb * uWbGains * uPostRawBoost;
            vec3 linearSrgb = max(uCamToSrgb * balanced, vec3(0.0));
            fragColor = vec4(linearSrgb, 1.0);
        }
    """

    // -------------------------------------------------------------------------
    // 3. PASS 2: FULL-RES 1:1 POLAROID EMULSION RENDER (OpenGL ES 3.0 -> RGBA8)
    // -------------------------------------------------------------------------

    const val STILL_VERTEX_SHADER = """#version 300 es
        layout(location = 0) in vec2 aPosition;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vFrameUv;

        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vFrameUv = aTexCoord;
        }
    """

    const val STILL_POLAROID_FRAGMENT_SHADER = """#version 300 es
        precision highp float;

        uniform sampler2D uSourceTex;
        uniform int uRotationDegrees;
        uniform vec2 uCropScale;
        uniform vec2 uTexelStep;
        uniform float uInputIsLinear;
        uniform float uMipLodScale;

        in vec2 vFrameUv;
        out vec4 fragColor;
    """ + SHARED_POLAROID_CORE_GLSL + """
        vec2 mapFrameToSourceUv(vec2 frameUv) {
            vec2 cropped = (frameUv - 0.5) * uCropScale + 0.5;
            if (uRotationDegrees == 90) return vec2(cropped.y, 1.0 - cropped.x);
            else if (uRotationDegrees == 180) return vec2(1.0 - cropped.x, 1.0 - cropped.y);
            else if (uRotationDegrees == 270) return vec2(1.0 - cropped.y, cropped.x);
            else return cropped;
        }

        vec3 sampleLinearRgbLod(vec2 srcUv, float lod) {
            vec2 clampedUv = clamp(srcUv, vec2(0.0), vec2(1.0));
            vec3 rgb = max(textureLod(uSourceTex, clampedUv, lod * uMipLodScale).rgb, vec3(0.0));
            return (uInputIsLinear > 0.5) ? rgb : pow(clamp(rgb, 0.0, 1.0), vec3(2.2));
        }

        vec3 sampleFrameLinearRgbLod(vec2 frameUv, float lod) {
            return sampleLinearRgbLod(mapFrameToSourceUv(clamp(frameUv, vec2(0.0), vec2(1.0))), lod);
        }

        float rgbHighlightExcess(vec3 rgb, float threshold) {
            float peak = max(rgb.r, max(rgb.g, rgb.b));
            float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            return max(mix(luma, peak, 0.45) - threshold, 0.0);
        }

        void main() {
            vec2 invAspect = 1.0 / max(uOutputAspect, vec2(0.001));
            float minSrcDim = 1.0 / max(max(uTexelStep.x, uTexelStep.y), 0.00001);
            float effectiveMinPx = minSrcDim * min(uCropScale.x, uCropScale.y);

            vec2 dFromCenter = (vFrameUv - 0.5) * 2.0;
            float r2 = clamp(dot(dFromCenter, dFromCenter), 0.0, 1.5);
            // Smooth radial edge softness (strictly inside 79x79mm photo — Polaroid plastic frame stays crisp!)
            float edgeZone = smoothstep(0.18, 1.35, r2);

            // Balanced Polaroid plastic-lens low-pass Gaussian disc PSF (-20% radial edge blur):
            // Preserves authentic soft Polaroid character with crisper outer framing.
            float r1Uv = 0.0012 + 0.0012 * edgeZone;
            float r2Uv = 0.0023 + 0.0022 * edgeZone;
            float centerLod = clamp(log2(max(effectiveMinPx * (0.00125 + 0.00076 * edgeZone), 1.0)), 0.0, 1.5);
            float ring1Lod  = clamp(log2(max(effectiveMinPx * r1Uv * 0.95, 1.0)), 0.0, 1.9);
            float ring2Lod  = clamp(log2(max(effectiveMinPx * r2Uv * 0.95, 1.0)), 0.0, 2.4);

            // Subtle plastic-lens corner lateral chromatic aberration (-20% edge reduction)
            vec2 caShift = dFromCenter * (0.0009 * edgeZone) * invAspect;
            vec3 centerSoft = vec3(
                sampleFrameLinearRgbLod(vFrameUv + caShift, centerLod).r,
                sampleFrameLinearRgbLod(vFrameUv, centerLod).g,
                sampleFrameLinearRgbLod(vFrameUv - caShift, centerLod).b
            );

            vec2 s1 = vec2(r1Uv) * invAspect;
            vec3 ring1 = 0.25 * (
                sampleFrameLinearRgbLod(vFrameUv + vec2( s1.x,  s1.y), ring1Lod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2(-s1.x,  s1.y), ring1Lod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2( s1.x, -s1.y), ring1Lod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2(-s1.x, -s1.y), ring1Lod)
            );

            vec2 s2 = vec2(r2Uv) * invAspect;
            vec3 ring2 = 0.125 * (
                sampleFrameLinearRgbLod(vFrameUv + vec2( s2.x,  0.0), ring2Lod) +
                sampleFrameLinearRgbLod(vFrameUv - vec2( s2.x,  0.0), ring2Lod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2( 0.0,  s2.y), ring2Lod) +
                sampleFrameLinearRgbLod(vFrameUv - vec2( 0.0,  s2.y), ring2Lod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2( s2.x * 0.71,  s2.y * 0.71), ring2Lod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2(-s2.x * 0.71,  s2.y * 0.71), ring2Lod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2( s2.x * 0.71, -s2.y * 0.71), ring2Lod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2(-s2.x * 0.71, -s2.y * 0.71), ring2Lod)
            );

            // Balanced smooth Gaussian disc blend (-40% plastic-lens softness)
            vec3 opticRgb = centerSoft * 0.34 + ring1 * 0.42 + ring2 * 0.24;

            // Dreamy Polaroid Orton-style wide glow & creamy highlight bloom
            float bloomLod = clamp(log2(max(effectiveMinPx * 0.0085, 1.0)), 0.0, 3.8);
            vec2 bStep1 = vec2(0.0095) * invAspect;
            vec2 bStep2 = vec2(0.0220) * invAspect;
            vec3 d1 = sampleFrameLinearRgbLod(vFrameUv + vec2( bStep1.x,  bStep1.y), bloomLod);
            vec3 d2 = sampleFrameLinearRgbLod(vFrameUv + vec2(-bStep1.x,  bStep1.y), bloomLod);
            vec3 d3 = sampleFrameLinearRgbLod(vFrameUv + vec2( bStep1.x, -bStep1.y), bloomLod);
            vec3 d4 = sampleFrameLinearRgbLod(vFrameUv + vec2(-bStep1.x, -bStep1.y), bloomLod);
            vec3 d5 = sampleFrameLinearRgbLod(vFrameUv + vec2( bStep2.x,  0.0), bloomLod);
            vec3 d6 = sampleFrameLinearRgbLod(vFrameUv - vec2( bStep2.x,  0.0), bloomLod);
            vec3 d7 = sampleFrameLinearRgbLod(vFrameUv + vec2( 0.0,  bStep2.y), bloomLod);
            vec3 d8 = sampleFrameLinearRgbLod(vFrameUv - vec2( 0.0,  bStep2.y), bloomLod);

            vec3 dreamBlur = (d1 + d2 + d3 + d4) * 0.15 + (d5 + d6 + d7 + d8) * 0.10;
            float hAccum =
                (rgbHighlightExcess(d1, uBloomThreshold) + rgbHighlightExcess(d2, uBloomThreshold) +
                 rgbHighlightExcess(d3, uBloomThreshold) + rgbHighlightExcess(d4, uBloomThreshold)) * 0.15 +
                (rgbHighlightExcess(d5, uBloomThreshold) + rgbHighlightExcess(d6, uBloomThreshold) +
                 rgbHighlightExcess(d7, uBloomThreshold) + rgbHighlightExcess(d8, uBloomThreshold)) * 0.10;

            float dreamWeight = 0.20 * uDiffusionSoftness;
            vec3 dreamyRgb = mix(opticRgb, max(opticRgb, dreamBlur * 1.06), dreamWeight);
            float vig = applyPolaroidVignette(vFrameUv);
            vec3 litRgb = (dreamyRgb + uHalationTint * (hAccum * uBloomStrength)) * vig;
            fragColor = vec4(developPolaroidEmulsion(litRgb, vFrameUv), 1.0);
        }
    """
}

package com.voyagersquare.sx77.gl

/**
 * Unified GLSL shaders for SX-77's Polaroid SX-70 integral instant film emulation engine:
 * 1. Live 1:1 square viewfinder (GL_OES_EGL_image_external -> real-time 60fps preview)
 * 2. Linear 16-bit Bayer RAW demosaic pass (GL_R16UI -> floating-point linear sRGB)
 * 3. Full-resolution 1:1 still Polaroid development pass with:
 *    - Gentle plastic-lens optical character strictly inside the 79x79mm photo (subtle organic center
 *      softness, very mild smooth radial edge blur, faint corner CA — NEVER applied to the plastic frame)
 *    - Enhanced dreamy Orton-like Polaroid highlight mist & warm cream glow
 *    - Per-shot organic chemistry drift (yellow-green vs petrol-teal) & procedural chemical artifacts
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
        uniform vec3 uShadowTint;
        uniform vec3 uMidtoneTint;
        uniform vec3 uPaperTint;
        // Per-shot organic Polaroid chemistry drift & artifact uniforms
        uniform float uYellowGreenDrift;
        uniform float uShadowLiftDrift;
        uniform float uHighlightCreamDrift;
        uniform float uEdgeBleedStrength;
        uniform float uRollerLineStrength;
        uniform float uRollerLineY;
        uniform float uMicroSpeckleStrength;
        uniform float uArtifactMode;
        uniform float uArtifactCorner;
        uniform float uArtifactScale;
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
            v += valueNoise(p) * 0.60;
            v += valueNoise(p * 2.13 + vec2(17.3, 9.1)) * 0.28;
            v += valueNoise(p * 4.37 + vec2(41.7, 23.5)) * 0.12;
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
            // Soft Polaroid plastic-lens corner light falloff
            return clamp(1.0 - uVignetteStrength * r2 * 0.46, 0.66, 1.0);
        }

        // Procedural organic Polaroid TZ Artistic chemical artifacts
        // Note: in Android Bitmap glReadPixels output, uv.y=0 is TOP and uv.y=1 is BOTTOM.
        vec3 applyPolaroidChemicalArtifacts(vec3 col, vec2 uv) {
            float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));

            // 1. Smooth liquid yellow-olive / emerald chemical edge bleed (low-frequency fbm -> zero stepping)
            if (uEdgeBleedStrength > 0.01) {
                float edgeNoise = fbm2(uv * 5.2 + vec2(uGrainSeed * 1.7, uGrainSeed * 2.9));
                float bandWidth = 0.024 + edgeNoise * 0.026;
                float edgeMask = pow(1.0 - smoothstep(0.0, bandWidth, edgeDist), 1.4) * uEdgeBleedStrength;
                vec3 edgeTint = mix(vec3(0.66, 0.68, 0.25), vec3(0.14, 0.36, 0.24), smoothstep(0.28, 0.76, edgeNoise));
                col = mix(col, mix(col * edgeTint * 1.42, edgeTint, 0.42), clamp(edgeMask * 0.56, 0.0, 0.56));
            }

            // 2. Faint horizontal developer-roller pressure line
            if (uRollerLineStrength > 0.01) {
                float dy = abs(uv.y - uRollerLineY);
                float lineMask = exp(-dy * dy / (0.0026 * 0.0026)) * uRollerLineStrength;
                float streakVar = 0.72 + 0.55 * valueNoise(vec2(uv.x * 20.0 + uGrainSeed * 2.3, uRollerLineY * 17.0));
                col = mix(col, col + vec3(0.08, 0.09, 0.06), clamp(lineMask * streakVar * 0.68, 0.0, 0.15));
            }

            // 3. Sparse pinpoint white emulsion micro-speckles
            if (uMicroSpeckleStrength > 0.01) {
                vec2 cell = floor(uv * 185.0);
                vec2 f = fract(uv * 185.0) - 0.5;
                float rnd = hash12(cell + vec2(uGrainSeed * 7.3, uGrainSeed * 11.9));
                if (rnd > 0.9964 - uMicroSpeckleStrength * 0.0024) {
                    float d = length(f);
                    float speck = (1.0 - smoothstep(0.08, 0.32, d)) * uMicroSpeckleStrength;
                    col = mix(col, vec3(0.88, 0.87, 0.77), clamp(speck * 0.68, 0.0, 0.58));
                }
            }

            // Corner coordinates in final upright image space (0=TL, 1=TR, 2=BL, 3=BR)
            vec2 cornerPos = vec2(0.0, 0.0);
            if (uArtifactCorner > 0.5 && uArtifactCorner < 1.5) cornerPos = vec2(1.0, 0.0);
            else if (uArtifactCorner >= 1.5 && uArtifactCorner < 2.5) cornerPos = vec2(0.0, 1.0);
            else if (uArtifactCorner >= 2.5) cornerPos = vec2(1.0, 1.0);

            // 4. Mode 2: Feathered crystalline white reagent spread ("snowflake / dendritic branches")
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
                vec3 crystalColor = mix(vec3(0.75, 0.71, 0.69), vec3(0.90, 0.88, 0.79), veinPattern);
                col = mix(col, crystalColor, clamp(feather * 0.88, 0.0, 0.88));
            }

            // 5. Mode 3: Unspread dark-brown reagent top corner flap with frosty white crystalline rim
            if (uArtifactMode > 2.5 && uArtifactMode < 3.5 && uArtifactScale > 0.01) {
                vec2 rel = (uv - cornerPos) * vec2(1.0, 1.25);
                float r = length(rel);
                float edgeWarp = (fbm2(uv * 16.0 + vec2(uGrainSeed * 6.1, 3.7)) - 0.5) * 0.022;
                float cutoff = uArtifactScale * 0.80 + edgeWarp;
                float darkFlap = 1.0 - smoothstep(cutoff - 0.006, cutoff, r);
                float rimMask = smoothstep(cutoff - 0.012, cutoff - 0.002, r) *
                    (1.0 - smoothstep(cutoff, cutoff + 0.013, r));
                float rimTooth = smoothstep(0.32, 0.76, valueNoise(uv * 95.0 + vec2(uGrainSeed * 5.1, 2.3)));
                vec3 unspreadBrown = vec3(0.24, 0.19, 0.16);
                col = mix(col, unspreadBrown, clamp(darkFlap * 0.94, 0.0, 0.94));
                col = mix(col, vec3(0.86, 0.84, 0.77), clamp(rimMask * (0.55 + 0.45 * rimTooth) * 0.86, 0.0, 0.86));
            }

            // 6. Mode 4: Bottom opacification light-leak flames rising cleanly from bottom edge (uv.y = 1.0)
            if (uArtifactMode > 3.5 && uArtifactMode < 4.5 && uArtifactScale > 0.01) {
                float distFromBottom = 1.0 - uv.y;
                float bottomMask = 1.0 - smoothstep(0.0, uArtifactScale * 1.25, distFromBottom);
                float flameWave = fbm2(vec2(uv.x * 10.0 + uGrainSeed * 3.7, distFromBottom * 4.5));
                float flame = bottomMask * smoothstep(0.40, 0.80, flameWave);
                vec3 flameColor = vec3(0.85, 0.85, 0.78);
                col = mix(col, flameColor, clamp(flame * 0.52, 0.0, 0.52));
            }

            // 7. Mode 5: Dreamy warm-amber / olive-emerald chemical haze wash tucked into a corner
            if (uArtifactMode > 4.5 && uArtifactScale > 0.01) {
                float r = length(uv - cornerPos);
                float hazeNoise = fbm2(uv * 4.5 + vec2(uGrainSeed * 2.1, uGrainSeed * 4.7));
                float hazeMask = pow(1.0 - smoothstep(0.0, uArtifactScale * 3.2, r), 1.6) * (0.60 + 0.40 * hazeNoise);
                vec3 hazeColor = mix(vec3(0.84, 0.78, 0.42), vec3(0.22, 0.52, 0.44), step(0.5, fract(uGrainSeed * 0.37)));
                col = mix(col, mix(col, hazeColor, 0.55), clamp(hazeMask * 0.46, 0.0, 0.46));
            }

            return clamp(col, 0.0, 1.0);
        }

        vec3 developPolaroidEmulsion(vec3 linearRgb, vec2 frameUv) {
            float yg = uYellowGreenDrift;
            float lift = uShadowLiftDrift;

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
            float effContrast = clamp(uContrast - lift * 2.4, 0.90, 1.45);
            vec3 col = vec3(
                applyPolaroidToneCurve(dyeRgb.r, effBlackFloor, effContrast),
                applyPolaroidToneCurve(dyeRgb.g, effBlackFloor, effContrast),
                applyPolaroidToneCurve(dyeRgb.b, effBlackFloor, effContrast)
            );

            // 3. Hue-selective shifts: creamy mustard yellows & petrol-teal blues
            float yellowMask = clamp((min(col.r, col.g) - col.b) * 1.8, 0.0, 1.0);
            col.r += yellowMask * uWarmYellowShift * 0.11;
            col.g += yellowMask * (uWarmYellowShift * 0.04 + max(0.0, yg) * 0.045);

            float luma0 = dot(col, vec3(0.299, 0.587, 0.114));
            float skyBlueMask = clamp((col.b - col.r) * 1.7, 0.0, 1.0) * smoothstep(0.20, 0.72, luma0);
            col.g += skyBlueMask * uCyanSkyBias * 0.19;
            col.r -= skyBlueMask * uCyanSkyBias * 0.06;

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
            // Very gentle radial edge factor (starts gently past ~45% radius)
            float edgeZone = smoothstep(0.22, 1.35, r2);

            // Subtle plastic-lens corner lateral chromatic aberration (photo only, never the plastic frame)
            vec2 caShift = dFromCenter * (0.0014 * edgeZone) * invAspect;
            vec3 centerRgb = vec3(
                sampleFrameLinearRgb(vFrameUv + caShift).r,
                sampleFrameLinearRgb(vFrameUv).g,
                sampleFrameLinearRgb(vFrameUv - caShift).b
            );

            // Gentle plastic-lens softness: organic velvet center + very mild smooth edge blur
            vec2 softStep = vec2(0.0019 + 0.0036 * edgeZone) * invAspect;
            vec3 ring1 = 0.25 * (
                sampleFrameLinearRgb(vFrameUv + vec2( softStep.x,  softStep.y)) +
                sampleFrameLinearRgb(vFrameUv + vec2(-softStep.x,  softStep.y)) +
                sampleFrameLinearRgb(vFrameUv + vec2( softStep.x, -softStep.y)) +
                sampleFrameLinearRgb(vFrameUv + vec2(-softStep.x, -softStep.y))
            );
            float softMix = clamp(uDiffusionSoftness * 0.42 + edgeZone * 0.28, 0.0, 0.68);
            vec3 opticRgb = mix(centerRgb, ring1, softMix);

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

            // Dreamy soft Orton veil over upper midtones & highlights
            float dreamWeight = 0.16 * uDiffusionSoftness;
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
            // Very gentle radial edge blur curve (photo ONLY — Polaroid plastic frame stays razor crisp!)
            float edgeZone = smoothstep(0.22, 1.35, r2);

            // Subtle plastic-lens corner lateral chromatic aberration
            vec2 caShift = dFromCenter * (0.0014 * edgeZone) * invAspect;
            vec3 centerRgb = vec3(
                sampleFrameLinearRgbLod(vFrameUv + caShift, 0.0).r,
                sampleFrameLinearRgbLod(vFrameUv, 0.0).g,
                sampleFrameLinearRgbLod(vFrameUv - caShift, 0.0).b
            );

            // Mipmap-assisted silky plastic-lens PSF: gentle center soften + very mild radial edge blur
            float radiusUv = 0.0019 + 0.0038 * edgeZone;
            float softLod = clamp(log2(max(effectiveMinPx * radiusUv * 0.95, 1.0)), 0.0, 3.0);
            vec2 softStep = vec2(radiusUv) * invAspect;
            vec3 ringAvg = (
                sampleFrameLinearRgbLod(vFrameUv + vec2( softStep.x,  softStep.y), softLod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2(-softStep.x,  softStep.y), softLod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2( softStep.x, -softStep.y), softLod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2(-softStep.x, -softStep.y), softLod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2( softStep.x * 1.15, 0.0), softLod) +
                sampleFrameLinearRgbLod(vFrameUv - vec2( softStep.x * 1.15, 0.0), softLod) +
                sampleFrameLinearRgbLod(vFrameUv + vec2( 0.0, softStep.y * 1.15), softLod) +
                sampleFrameLinearRgbLod(vFrameUv - vec2( 0.0, softStep.y * 1.15), softLod)
            ) * 0.125;
            float softMix = clamp(uDiffusionSoftness * 0.44 + edgeZone * 0.30, 0.0, 0.72);
            vec3 opticRgb = mix(centerRgb, ringAvg, softMix);

            // Enhanced dreamy Polaroid Orton-style wide glow & creamy highlight bloom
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

            float dreamWeight = 0.18 * uDiffusionSoftness;
            vec3 dreamyRgb = mix(opticRgb, max(opticRgb, dreamBlur * 1.06), dreamWeight);
            float vig = applyPolaroidVignette(vFrameUv);
            vec3 litRgb = (dreamyRgb + uHalationTint * (hAccum * uBloomStrength)) * vig;
            fragColor = vec4(developPolaroidEmulsion(litRgb, vFrameUv), 1.0);
        }
    """
}

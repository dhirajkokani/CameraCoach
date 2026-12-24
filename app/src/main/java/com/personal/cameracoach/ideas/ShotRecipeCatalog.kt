package com.personal.cameracoach.ideas

data class ShotRecipe(
    val id: String,
    val title: String,
    val category: String,
    val embeddingText: String,
    val steps: List<String>
)

/**
 * 60 original offline shot recipes across Portrait (15), Full body (15), Food (15), and Scenery (15).
 * Every recipe has 3–4 concrete physical steps the photographer can try right away.
 */
object ShotRecipeCatalog {

    val recipes: List<ShotRecipe> = listOf(
        // ---------------- PORTRAIT (15) ----------------
        ShotRecipe(
            id = "p01",
            title = "45° Window Light Portrait",
            category = "Portrait",
            embeddingText = "soft natural side window light portrait indoor face gentle shadow",
            steps = listOf(
                "Ask your subject to stand two feet from a window facing sideways.",
                "Step slightly behind the window plane so light hits one cheek at 45°.",
                "Keep the background darker than the face for clean separation."
            )
        ),
        ShotRecipe(
            id = "p02",
            title = "Clean Wall Minimalist",
            category = "Portrait",
            embeddingText = "minimalist portrait person against plain neutral wall clean background",
            steps = listOf(
                "Place the subject one meter forward from the plain wall to soften shadows.",
                "Hold the phone at eye level with the eyes on the upper third line.",
                "Tap the subject's eyes to lock focus and lower exposure slightly."
            )
        ),
        ShotRecipe(
            id = "p03",
            title = "Open-Shade Outdoor Glow",
            category = "Portrait",
            embeddingText = "outdoor portrait in open shade under building overhang soft even light",
            steps = listOf(
                "Move into the shadow edge of a building or tree facing the open sky.",
                "Angle the phone so bright sky reflects softly into the subject's eyes.",
                "Zoom slightly or step back two steps to reduce wide-angle distortion."
            )
        ),
        ShotRecipe(
            id = "p04",
            title = "Golden-Hour Rim Light",
            category = "Portrait",
            embeddingText = "warm sunset golden hour backlit portrait glowing hair rim light",
            steps = listOf(
                "Position the low sun just behind your subject's shoulder out of frame.",
                "Raise exposure slightly if the face looks dark against the glow.",
                "Tilt the phone a few degrees left or right to eliminate lens haze."
            )
        ),
        ShotRecipe(
            id = "p05",
            title = "Over-the-Shoulder Glance",
            category = "Portrait",
            embeddingText = "portrait looking back over shoulder candid warm expression",
            steps = listOf(
                "Stand slightly behind the subject while they face away toward soft light.",
                "Ask them to turn only their chin and eyes toward the lens.",
                "Frame them on one vertical third line leaving space where they look."
            )
        ),
        ShotRecipe(
            id = "p06",
            title = "Foreground Foliage Peek",
            category = "Portrait",
            embeddingText = "portrait framed through leaves flowers foreground blur natural depth",
            steps = listOf(
                "Hold a single leaf or flower close to one edge of the camera lens.",
                "Tap firmly on the subject's face behind it so the foreground blurs.",
                "Shift the phone slowly sideways until the face stays completely clear."
            )
        ),
        ShotRecipe(
            id = "p07",
            title = "Seated Cafe Storytelling",
            category = "Portrait",
            embeddingText = "person sitting at cafe table coffee cup warm indoor ambient portrait",
            steps = listOf(
                "Sit across the table and hold the phone slightly above tabletop height.",
                "Place the cup or book in the lower foreground on the opposite third.",
                "Rest both elbows on the table to stay rock-steady in warm indoor light."
            )
        ),
        ShotRecipe(
            id = "p08",
            title = "Low-Angle Hero Headshot",
            category = "Portrait",
            embeddingText = "confident portrait looking slightly down at low angle sky architecture",
            steps = listOf(
                "Drop the phone down to chest height and tilt gently upward.",
                "Check that nostrils and chin still look natural with a slight lean forward.",
                "Use clean sky, ceiling lines, or tall arches behind the shoulders."
            )
        ),
        ShotRecipe(
            id = "p09",
            title = "High-Angle Soft Selfie",
            category = "Portrait",
            embeddingText = "close up selfie portrait flattering slightly high camera angle",
            steps = listOf(
                "Hold the phone just above forehead height facing a bright window.",
                "Tilt the lens gently down and tuck your chin slightly toward the light.",
                "Keep shoulders angled 20° rather than flat square to the lens."
            )
        ),
        ShotRecipe(
            id = "p10",
            title = "Side Profile Silhouette",
            category = "Portrait",
            embeddingText = "side profile face silhouette bright window doorway dramatic contrast",
            steps = listOf(
                "Place the subject directly in front of a bright window or doorway.",
                "Rotate them 90° so the nose, lips, and chin outline clearly.",
                "Tap the bright window and slide exposure down until the face goes dark."
            )
        ),
        ShotRecipe(
            id = "p11",
            title = "Doorway Frame Within Frame",
            category = "Portrait",
            embeddingText = "portrait framed inside open doorway hallway leading lines natural light",
            steps = listOf(
                "Step two paces back inside the dimmer room looking out through the door.",
                "Center the subject between the two vertical door edges while keeping level.",
                "Let the outdoor light illuminate the front of the subject evenly."
            )
        ),
        ShotRecipe(
            id = "p12",
            title = "Mirror Reflection Portrait",
            category = "Portrait",
            embeddingText = "mirror reflection portrait holding camera aesthetic indoor room",
            steps = listOf(
                "Stand slightly off to one side of the mirror so light hits your face.",
                "Hold the phone steady at chest height and angle slightly upward.",
                "Wipe the mirror spot in front of the lens and tap your reflection to focus."
            )
        ),
        ShotRecipe(
            id = "p13",
            title = "Night Street Neon Glow",
            category = "Portrait",
            embeddingText = "night street portrait colorful neon sign shop window glow bokeh",
            steps = listOf(
                "Stand facing a bright shopfront or colored sign just out of frame.",
                "Slide exposure down slightly so bright street signs do not clip white.",
                "Brace elbows tightly against your ribs and wait for the steady indicator."
            )
        ),
        ShotRecipe(
            id = "p14",
            title = "Tight Eye-Level Close-Up",
            category = "Portrait",
            embeddingText = "tight close up face portrait eyes detail shallow depth expression",
            steps = listOf(
                "Step close enough to fill the frame from collarbone to forehead.",
                "Keep the phone strictly level and align eyes on the upper third line.",
                "Ask the subject to exhale and relax their shoulders before you shoot."
            )
        ),
        ShotRecipe(
            id = "p15",
            title = "Two-Person Diagonal Framing",
            category = "Portrait",
            embeddingText = "two people friends couple portrait close together happy outdoor",
            steps = listOf(
                "Have the slightly taller person stand half a step closer or lean in.",
                "Bring heads gently together at slightly different heights for flow.",
                "Hold the phone at the middle eye level and double-check both edges."
            )
        ),

        // ---------------- FULL BODY (15) ----------------
        ShotRecipe(
            id = "fb01",
            title = "Low Waist-Level Elongation",
            category = "Full body",
            embeddingText = "full body fashion portrait shot from waist height street tall look",
            steps = listOf(
                "Lower the phone down to waist or hip height and keep it near vertical.",
                "Leave roughly 10% headroom and place shoes just above the bottom edge.",
                "Have the subject shift weight onto the back leg and step one foot forward."
            )
        ),
        ShotRecipe(
            id = "fb02",
            title = "Walking Mid-Stride Street",
            category = "Full body",
            embeddingText = "full body person walking street candid movement urban sidewalk",
            steps = listOf(
                "Stand three to four meters ahead along a clean sidewalk line.",
                "Ask the subject to walk slowly toward you looking slightly past the lens.",
                "Tap to focus on their torso and shoot when the front heel touches down."
            )
        ),
        ShotRecipe(
            id = "fb03",
            title = "Staircase Vertical Lines",
            category = "Full body",
            embeddingText = "full body person standing or sitting on outdoor stairs symmetry",
            steps = listOf(
                "Place the subject three steps up while you shoot from the landing below.",
                "Line up horizontal step edges with your screen horizon indicator.",
                "Have them rest one hand loosely on the railing to create an open elbow."
            )
        ),
        ShotRecipe(
            id = "fb04",
            title = "Leading-Lines Walkway",
            category = "Full body",
            embeddingText = "full body person standing in middle of corridor path leading lines",
            steps = listOf(
                "Find a bridge, hallway, or tiled walkway with converging floor lines.",
                "Position the subject centered where the lines draw toward their waist.",
                "Keep the phone strictly upright so side pillars stay parallel."
            )
        ),
        ShotRecipe(
            id = "fb05",
            title = "Wall Lean Casual Stance",
            category = "Full body",
            embeddingText = "full body person leaning casually against textured wall brick concrete",
            steps = listOf(
                "Ask the subject to lean one shoulder lightly against a clean wall.",
                "Bend the outer knee slightly so both legs do not stack straight.",
                "Step back parallel to the wall so vertical bricks stay straight."
            )
        ),
        ShotRecipe(
            id = "fb06",
            title = "Wide Landscape Tiny Figure",
            category = "Full body",
            embeddingText = "small person full body surrounded by vast landscape hill beach sky",
            steps = listOf(
                "Step far back so the person fills only about one fifth of the height.",
                "Place the subject on a lower third intersection facing into the view.",
                "Keep the horizon crisp and green on your level indicator."
            )
        ),
        ShotRecipe(
            id = "fb07",
            title = "Archway Center Balance",
            category = "Full body",
            embeddingText = "full body standing centered inside architectural arch monument doorway",
            steps = listOf(
                "Stand dead center facing the arch and align left/right edges evenly.",
                "Hold the phone at chest level and straighten tilt until green.",
                "Leave space above the subject's head so the full arch curve fits inside."
            )
        ),
        ShotRecipe(
            id = "fb08",
            title = "Seated Full-Outfit Bench",
            category = "Full body",
            embeddingText = "full body person sitting relaxed on park bench urban seating shoes visible",
            steps = listOf(
                "Position the subject diagonally across the bench facing open light.",
                "Step back to knee height and tilt slightly so both shoes stay inside.",
                "Ask them to place one foot slightly ahead of the other."
            )
        ),
        ShotRecipe(
            id = "fb09",
            title = "Shadow & Sun Split Frame",
            category = "Full body",
            embeddingText = "full body dramatic sunlight shadow line geometric street photography",
            steps = listOf(
                "Look for a sharp sunlight band on the ground or wall.",
                "Have the subject step so their upper body catches the sunlit pocket.",
                "Drop exposure slightly so the shadow side turns deep and clean."
            )
        ),
        ShotRecipe(
            id = "fb10",
            title = "Puddle Reflection Mirror",
            category = "Full body",
            embeddingText = "full body reflection in puddle wet street rain symmetrical photo",
            steps = listOf(
                "Flip the phone upside down so the lens sits almost touching the puddle.",
                "Move slowly forward until the reflection mirrors head to toe.",
                "Hold very steady and keep the horizon split near the middle."
            )
        ),
        ShotRecipe(
            id = "fb11",
            title = "Side-Angle Street Crosswalk",
            category = "Full body",
            embeddingText = "full body crossing zebra stripes crosswalk city street clean lines",
            steps = listOf(
                "Stand at the curb aligned with the painted white crosswalk stripes.",
                "Keep the phone low and level so stripes lead straight to the subject.",
                "Capture as they take one long step looking slightly off-camera."
            )
        ),
        ShotRecipe(
            id = "fb12",
            title = "Back-View Story Frame",
            category = "Full body",
            embeddingText = "full body person seen from behind looking at view street horizon",
            steps = listOf(
                "Walk three paces behind the subject along a path or balcony.",
                "Place them on the left or right vertical third line facing the vista.",
                "Pause for a still posture and level the background horizon carefully."
            )
        ),
        ShotRecipe(
            id = "fb13",
            title = "Corner Pillar Peek",
            category = "Full body",
            embeddingText = "full body standing near building corner pillar city depth",
            steps = listOf(
                "Place the subject one step out past a vertical corner column.",
                "Angle your position 30° so the street recedes softly behind them.",
                "Check that outstretched hands or elbows stay clear of frame edges."
            )
        ),
        ShotRecipe(
            id = "fb14",
            title = "Golden-Hour Long Shadow",
            category = "Full body",
            embeddingText = "full body long afternoon shadow stretched across ground sunset",
            steps = listOf(
                "Stand perpendicular to the low sun so the shadow stretches sideways.",
                "Step back far enough to include the person plus the full shadow shape.",
                "Lower exposure gently to make the shadow silhouette crisp."
            )
        ),
        ShotRecipe(
            id = "fb15",
            title = "Dynamic Turn & Fabric Motion",
            category = "Full body",
            embeddingText = "full body spinning dress jacket scarf movement joyful outdoor",
            steps = listOf(
                "Choose bright outdoor shade or daylight to freeze crisp motion.",
                "Frame slightly looser on both left and right edges for swinging fabric.",
                "Ask the subject to pause at the top of the turn as you tap shutter."
            )
        ),

        // ---------------- FOOD (15) ----------------
        ShotRecipe(
            id = "fd01",
            title = "90° True Flat-Lay Table",
            category = "Food",
            embeddingText = "overhead flat lay top down food plate table coffee spread",
            steps = listOf(
                "Stand up and point the phone straight down until the bubble turns green.",
                "Center the hero plate and align napkins or forks neatly along grid lines.",
                "Keep your body out of the window light so no shadow falls on the food."
            )
        ),
        ShotRecipe(
            id = "fd02",
            title = "45° Diner's Perspective",
            category = "Food",
            embeddingText = "45 degree angle food bowl plate dining table fork appetizing",
            steps = listOf(
                "Sit normally and hold the phone at roughly 45° looking into the bowl.",
                "Push the main dish slightly toward the center-lower third.",
                "Angle a glass or spoon softly into an upper corner for balance."
            )
        ),
        ShotRecipe(
            id = "fd03",
            title = "Eye-Level Burger Stack",
            category = "Food",
            embeddingText = "eye level low angle burger sandwich cake tall layered food",
            steps = listOf(
                "Rest the bottom edge of the phone directly on the table surface.",
                "Slide slightly back and tilt upright so all food layers stack clearly.",
                "Keep the table edge straight and level across the lower third."
            )
        ),
        ShotRecipe(
            id = "fd04",
            title = "Backlit Steam & Drinks",
            category = "Food",
            embeddingText = "coffee tea glass drink backlit window light steam glow translucent",
            steps = listOf(
                "Place the cup directly between the bright window and your phone.",
                "Lower camera angle so steam or ice catches the glowing rim light.",
                "Slide exposure down a notch so the liquid stays rich, not washed out."
            )
        ),
        ShotRecipe(
            id = "fd05",
            title = "Side-Window Texture Hero",
            category = "Food",
            embeddingText = "crusty bread pastry curry food dramatic side window light texture",
            steps = listOf(
                "Move the plate near a window so light grazes across from the left or right.",
                "Turn off overhead yellow ceiling lights to avoid mixed color casts.",
                "Focus directly on the crispiest texture nearest the camera."
            )
        ),
        ShotRecipe(
            id = "fd06",
            title = "Tight Macro Garnish Detail",
            category = "Food",
            embeddingText = "close up macro food detail herbs sauce noodles glistening texture",
            steps = listOf(
                "Move in close until the dish edges fall off the frame deliberately.",
                "Tap the front-most shiny garnish or sauce swirl to lock sharp focus.",
                "Hold elbows on the table until the steady indicator clears."
            )
        ),
        ShotRecipe(
            id = "fd07",
            title = "Diagonal Table Spread",
            category = "Food",
            embeddingText = "multiple dishes restaurant table diagonal overhead feast sharing",
            steps = listOf(
                "Arrange three plates or bowls along a gentle diagonal across the table.",
                "Shoot flat-lay overhead keeping the bubble target green.",
                "Leave a small breathing gap of clean tabletop between each dish."
            )
        ),
        ShotRecipe(
            id = "fd08",
            title = "Pour / Drizzle Action Shot",
            category = "Food",
            embeddingText = "pouring coffee syrup sauce spoon drizzle food action dynamic",
            steps = listOf(
                "Set the phone on a cup or brace both wrists firmly near table level.",
                "Tap focus on the cup rim or pancake top before pouring starts.",
                "Position the window behind or beside the stream so the pour gleams."
            )
        ),
        ShotRecipe(
            id = "fd09",
            title = "Hand-Held Street Snack",
            category = "Food",
            embeddingText = "hand holding street food cone wrap snack blurred background outdoor",
            steps = listOf(
                "Extend one hand toward a colorful street background or clean wall.",
                "Hold the phone just slightly closer to the snack for crisp depth.",
                "Keep the sky or bright storefront away from directly behind the food."
            )
        ),
        ShotRecipe(
            id = "fd10",
            title = "Odd-Number Rule of Three",
            category = "Food",
            embeddingText = "three pastries cookies cups fruit simple minimalist food arrangement",
            steps = listOf(
                "Group three matching items (or five small ones) in a loose triangle.",
                "Switch to overhead flat-lay and align the main piece on a thirds dot.",
                "Clear stray crumbs or receipts from the frame corners."
            )
        ),
        ShotRecipe(
            id = "fd11",
            title = "Single Bite Cross-Section",
            category = "Food",
            embeddingText = "cut sandwich slice cake fruit cross section interior layers closeup",
            steps = listOf(
                "Turn the cut face directly toward the window light for bright detail.",
                "Position the phone nearly parallel to the cut surface.",
                "Drop the phone halfway down so the stack looks substantial and crisp."
            )
        ),
        ShotRecipe(
            id = "fd12",
            title = "Dark Moody Table Contrast",
            category = "Food",
            embeddingText = "moody dark background gourmet plate low key food lighting dramatic",
            steps = listOf(
                "Place the dish on a dark wood, slate, or matte napkin surface.",
                "Shade the far side with a notebook or menu so shadows fall softly.",
                "Slide the exposure bar down -0.7 to -1.0 EV for rich deep blacks."
            )
        ),
        ShotRecipe(
            id = "fd13",
            title = "Lift & Pull Texture Shot",
            category = "Food",
            embeddingText = "lifting noodles pasta cheese pull fork chopsticks food closeup",
            steps = listOf(
                "Keep the phone at low 20–30° angle slightly above the bowl rim.",
                "Have one hand lift the fork straight up against a darker background.",
                "Lock focus right on the lifted strands before tapping the shutter."
            )
        ),
        ShotRecipe(
            id = "fd14",
            title = "Morning Coffee & Window Sill",
            category = "Food",
            embeddingText = "morning coffee cup book croissant windowsill soft sunlight",
            steps = listOf(
                "Place the cup on the inner corner of a sunlit sill or bright edge.",
                "Frame a slice of window light diagonal across the wood grain.",
                "Pull slightly back so the empty space feels calm and airy."
            )
        ),
        ShotRecipe(
            id = "fd15",
            title = "Framing With Negative Space",
            category = "Food",
            embeddingText = "plate placed corner table clean empty space minimalist food photo",
            steps = listOf(
                "Slide your plate into the bottom-right or bottom-left grid third.",
                "Keep the opposite two-thirds clean tabletop, cloth, or tray.",
                "Hold strictly level overhead until the flat-lay bubble turns green."
            )
        ),

        // ---------------- SCENERY (15) ----------------
        ShotRecipe(
            id = "sc01",
            title = "Sky-First Lower Third",
            category = "Scenery",
            embeddingText = "dramatic clouds sunset sky landscape lower horizon rule of thirds",
            steps = listOf(
                "Tilt the phone slightly up so the ground fills only the bottom third.",
                "Level the horizon until the indicator turns green.",
                "Tap the brightest cloud band and ease exposure down to keep color."
            )
        ),
        ShotRecipe(
            id = "sc02",
            title = "Foreground Anchor Landscape",
            category = "Scenery",
            embeddingText = "scenic landscape rocks flowers branch foreground leading to mountains",
            steps = listOf(
                "Crouch close to a rock, flower patch, or railing in the near bottom.",
                "Place that anchor in the lower third with the vista stretching beyond.",
                "Keep the distant horizon straight using the green level bar."
            )
        ),
        ShotRecipe(
            id = "sc03",
            title = "Vanishing Road Leading Line",
            category = "Scenery",
            embeddingText = "road highway railway path leading into distance trees sunset scenery",
            steps = listOf(
                "Stand safely near the center or shoulder where edges sweep inward.",
                "Lower the phone to waist height to emphasize road texture near you.",
                "Aim the vanishing point near the center or upper third intersection."
            )
        ),
        ShotRecipe(
            id = "sc04",
            title = "Symmetrical Water Reflection",
            category = "Scenery",
            embeddingText = "calm lake river pond mirror reflection sky trees symmetrical landscape",
            steps = listOf(
                "Put the water shoreline directly along the vertical center line.",
                "Hold carefully level until the horizon reads within 0.5°.",
                "Brace against a rail or wall to keep crisp mirror ripples sharp."
            )
        ),
        ShotRecipe(
            id = "sc05",
            title = "Looking Straight Up Canopy",
            category = "Scenery",
            embeddingText = "trees forest canopy tall buildings looking straight up sky geometry",
            steps = listOf(
                "Step beneath tall trees or towers and point the back camera straight up.",
                "Rotate your body slowly until trunks or facades fan out symmetrically.",
                "Tap the bright sky patch between branches to balance exposure."
            )
        ),
        ShotRecipe(
            id = "sc06",
            title = "Layered Hills Depth Stack",
            category = "Scenery",
            embeddingText = "misty mountains rolling hills layered ridges morning golden light",
            steps = listOf(
                "Place the horizon line near the upper third to show all ridges below.",
                "Shift a few steps left or right so foreground trees frame one side.",
                "Ease exposure down slightly so hazy distant layers keep contrast."
            )
        ),
        ShotRecipe(
            id = "sc07",
            title = "Natural Branch/Arch Framing",
            category = "Scenery",
            embeddingText = "scenery framed through arch window cave tree branches viewpoint",
            steps = listOf(
                "Step a couple of paces back into the shade behind the arch or branches.",
                "Keep the distant landmark centered in the brightest opening.",
                "Tap the distant sunlit view so highlights hold detail."
            )
        ),
        ShotRecipe(
            id = "sc08",
            title = "Ground-Level Texture Sweep",
            category = "Scenery",
            embeddingText = "sand ripples cobblestones beach waves low angle foreground landscape",
            steps = listOf(
                "Bring the phone down just above ankle height tilted gently forward.",
                "Align repeating ripples or stones leading away toward the horizon.",
                "Turn on the grid to keep the far horizon on the top third line."
            )
        ),
        ShotRecipe(
            id = "sc09",
            title = "Clean Minimalist Horizon",
            category = "Scenery",
            embeddingText = "minimalist ocean desert sky flat horizon calm empty space",
            steps = listOf(
                "Remove distracting poles or trash cans from the side edges.",
                "Place a single tiny focal point (boat, tree, buoy) on a thirds dot.",
                "Make the horizon strictly level until the bar glows emerald green."
            )
        ),
        ShotRecipe(
            id = "sc10",
            title = "City Verticals Straight-On",
            category = "Scenery",
            embeddingText = "city street building facade straight architecture symmetric urban",
            steps = listOf(
                "Stand squarely opposite the facade rather than tilted from beneath.",
                "Keep the phone upright perpendicular to the ground so walls stay vertical.",
                "Align window rows horizontally along the rule-of-thirds grid."
            )
        ),
        ShotRecipe(
            id = "sc11",
            title = "Blue-Hour Dusk Lights",
            category = "Scenery",
            embeddingText = "blue hour twilight evening city skyline street lamps warm lights",
            steps = listOf(
                "Shoot within 20 minutes after sunset while sky still holds deep blue.",
                "Rest the phone on a solid ledge, wall, or rail before shutter press.",
                "Lower exposure gently so glowing lamps stay crisp with blue sky."
            )
        ),
        ShotRecipe(
            id = "sc12",
            title = "Diagonal Shadow Geometry",
            category = "Scenery",
            embeddingText = "sunlight geometric shadows staircase plaza wall minimal architecture",
            steps = listOf(
                "Wait or walk until a strong diagonal shadow cuts across a clean wall.",
                "Frame strictly straight horizontally so shadows drive the angle.",
                "Slide exposure down -0.5 to -1.0 EV to punch up light/shadow contrast."
            )
        ),
        ShotRecipe(
            id = "sc13",
            title = "Balcony / Rooftop Vista",
            category = "Scenery",
            embeddingText = "city view balcony rooftop sunset skyline railing overlook",
            steps = listOf(
                "Hold the phone just past the balcony rail so clutter drops away.",
                "Or keep a sleek diagonal edge of the railing in one lower corner.",
                "Level the distant skyline and brace your wrists against the ledge."
            )
        ),
        ShotRecipe(
            id = "sc14",
            title = "Rainy Window Reflections",
            category = "Scenery",
            embeddingText = "raindrops on window glass blurred street lights cozy city view",
            steps = listOf(
                "Move close to the wet glass with street lights glowing outside.",
                "Tap directly on a crisp raindrop so the city behind turns soft.",
                "Hold very steady and keep window mullions aligned to grid lines."
            )
        ),
        ShotRecipe(
            id = "sc15",
            title = "Diagonal River / Coast Curve",
            category = "Scenery",
            embeddingText = "curved coastline beach river bending S curve aerial view scenery",
            steps = listOf(
                "Find a slight bend in the shoreline, trail, or stream ahead.",
                "Shift sideways until the curve enters from a bottom corner and bends out.",
                "Set the horizon near the top third to give the curved line room."
            )
        )
    )
}

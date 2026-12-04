# THE VANGUARD: LAST LIGHT - an original comic-book epic. All characters and story are original.
# voices
N, NOVA, IRON, VOLT, CINDER, ECHO, TIDE, SHADE, KING, MOURN, GIRL, ELDER = \
    "N", "NOVA", "IRON", "VOLT", "CINDER", "ECHO", "TIDE", "SHADE", "KING", "MOURN", "GIRL", "ELDER"
VOICE = {N: ("bm_george", 0.92), NOVA: ("af_nova", 0.95), IRON: ("am_onyx", 0.85), VOLT: ("am_puck", 1.08),
         CINDER: ("bf_emma", 1.0), ECHO: ("am_eric", 1.0), TIDE: ("af_kore", 0.92), SHADE: ("bf_isabella", 0.9),
         KING: ("am_fenrir", 0.78), MOURN: ("bm_lewis", 0.85), GIRL: ("af_sky", 1.05), ELDER: ("bm_fable", 0.8)}

# chars: (id, x, pose, scale, facing)   poses: stand fly punch cast kneel run fallen float
S = []
def shot(bg, lines, chars=(), fx=(), sfx=None, part=None, cam="push", extra=0.0):
    S.append(dict(bg=bg, lines=list(lines), chars=list(chars), fx=list(fx), sfx=sfx, part=part, cam=cam, extra=extra))

shot("title", [], part="TITLE")

# ---------------- ISSUE ONE: THE QUIET
shot("space", [(N, "Long ago, on the far side of the galaxy, a guardian named Oren watched over a dying star. When it finally went dark, his grief turned into hunger. He stopped protecting light. He started eating it."),
               (N, "Now they call him the Hollow King. Every world that gives up hope makes him stronger. And tonight, he has turned his eyes toward Earth.")],
     chars=[("king", 1300, "float", 2.2, -1)], fx=["stars_dying"], part="ISSUE ONE: THE QUIET", cam="pull")
shot("city_day", [(N, "Solara City. Ten million people, a harbour full of ships, and a skyline built by dreamers."),
                  (N, "Once, it was protected by the Vanguard, seven heroes who believed that no one should ever have to stand alone.")],
     chars=[("volt", 500, "run", 0.9, 1), ("cinder", 1450, "fly", 1.0, -1)], fx=["birds"], cam="pan")
shot("hq_empty", [(N, "But a year ago, at the moon colony of Halcyon, the Vanguard failed. Two thousand people were saved. Three hundred were not."),
                  (N, "After that, the team broke apart. Their headquarters went quiet. And their leader disappeared.")],
     fx=["dust"], cam="push")
shot("lighthouse", [(N, "Nova Ray, the brightest of them, had locked her light away in a lighthouse at the edge of the world."),
                    (NOVA, "Every night I light this lamp, and every night I think about the ships I couldn't bring home."),
                    (ECHO, "Nova. It's Echo. Please don't hang up. Something is happening out there. Something big.")],
     chars=[("nova", 760, "stand", 1.1, 1), ("echo_holo", 1200, "stand", 1.0, -1)], fx=["sea_night"], cam="push")
shot("lab", [(ECHO, "Look at this. Vega. Altair. Deneb. Stars that have burned for millions of years, all going dark in the same week. And the darkness is moving. Toward us."),
             (VOLT, "Okay, okay, I ran here from three cities away, so this had better be important. Whoa. Is that a hole in space?"),
             (ECHO, "It's not a hole, Volt. It's a mouth.")],
     chars=[("echo", 650, "stand", 1.1, 1), ("volt", 1300, "stand", 0.9, -1)], fx=["screens"], cam="push")
shot("storm", [(N, "At sunset, the sky over Solara split open."),
               (MOURN, "People of Earth. I am Mourn, herald of the Hollow King. Your sun will be his. Kneel, and your ending will be gentle.")],
     chars=[("mourn", 960, "float", 1.6, 0), ("wraith", 400, "float", 0.8, 1), ("wraith", 1500, "float", 0.8, -1), ("wraith", 1200, "float", 0.6, -1)],
     fx=["lightning", "crack_sky"], sfx="KRAKA-THOOM!", cam="shake")
shot("city_battle", [(VOLT, "Gentle? Buddy, have you met Earth? We don't do gentle!"),
                     (CINDER, "Volt, you never wait for a plan!"),
                     (VOLT, "The plan is: punch the scary ghosts. Very fast.")],
     chars=[("volt", 500, "run", 0.9, 1), ("cinder", 1350, "cast", 1.0, -1), ("wraith", 900, "float", 0.8, -1), ("wraith", 1650, "float", 0.7, -1)],
     fx=["speedlines", "fire_beam"], sfx="ZZZAP!", cam="shake")
shot("city_battle", [(IRON, "Then I will do the slow part."),
                     (N, "From the harbour rose Ironwood, a giant of living oak, as old as the hills. Each step shook the street."),
                     (IRON, "Leave. This. City.")],
     chars=[("iron", 1100, "punch", 1.5, -1), ("wraith", 1500, "float", 0.9, -1), ("wraith", 1700, "float", 0.7, -1)],
     fx=["debris", "impact"], sfx="KRRRASH!", cam="shake")
shot("storm", [(MOURN, "Three broken heroes, without their light. This is all that stands against the King? How sad."),
               (N, "Mourn raised his hand, and the shadows poured down like rain.")],
     chars=[("mourn", 1200, "cast", 1.5, -1), ("cinder", 500, "kneel", 1.0, 1), ("volt", 700, "fallen", 0.9, 1)],
     fx=["void_beam"], sfx="VWOOOM", cam="push")
shot("city_battle", [(NOVA, "Not gentle. And not today."),
                     (N, "Like a sunrise in the middle of the night, Nova Ray had come home.")],
     chars=[("nova", 960, "fly", 1.2, 1), ("mourn", 1600, "float", 1.3, -1), ("volt", 400, "kneel", 0.9, 1)],
     fx=["light_burst"], sfx="FWOOOOSH!", cam="shake", extra=2)
shot("storm", [(MOURN, "So the lighthouse keeper remembers how to shine. Enjoy it. In seven days, your sun goes dark, and the King will drink every last drop of it."),
               (N, "And with a sound like a door closing on the world, Mourn was gone.")],
     chars=[("mourn", 1100, "float", 1.3, -1), ("nova", 600, "float", 1.1, 1)], fx=["portal"], cam="pull")

# ---------------- ISSUE TWO: SEVEN DAYS
shot("hq", [(CINDER, "So she just shows up after a year, and we pretend nothing happened?"),
            (NOVA, "No. Something did happen. I left you. I was wrong, and I'm sorry. But I'm here now, if you'll have me."),
            (IRON, "A tree does not ask the sun where it has been. It is simply glad of the warmth.")],
     chars=[("cinder", 450, "stand", 1.0, 1), ("nova", 960, "stand", 1.1, 0), ("iron", 1450, "stand", 1.4, -1)],
     part="ISSUE TWO: SEVEN DAYS", cam="push")
shot("hq", [(SHADE, "Touching. Truly. But if you're done hugging, I've been following the Hollow King for two years."),
            (VOLT, "Ahh! Shade! Where did you even come from? Was she in the curtains this whole time?"),
            (SHADE, "I'm always in the curtains.")],
     chars=[("shade", 700, "stand", 1.0, 1), ("volt", 1250, "stand", 0.9, -1)], fx=["shadow_mist"], cam="push")
shot("map", [(SHADE, "He doesn't conquer worlds with armies. He waits. He lets fear do the work. Every person who decides it's hopeless becomes a little more of his strength."),
             (ECHO, "So the despair isn't a side effect. It's his food supply."),
             (SHADE, "Exactly. Before he takes a sun, he takes the people's belief that tomorrow is worth fighting for.")],
     chars=[("shade", 450, "stand", 1.0, 1), ("echo", 1500, "stand", 1.0, -1)], fx=["holo_map"], cam="push")
shot("lab", [(ECHO, "If we want to fight something that eats light, we need more light than he's ever seen. There's one power source big enough. The Tide Engine, under the sea, in the kingdom of Thalassa."),
             (NOVA, "Then we go to Thalassa. Tonight.")],
     chars=[("echo", 700, "cast", 1.0, 1), ("nova", 1300, "stand", 1.1, -1)], fx=["screens"], cam="pan")
shot("ocean_city", [(N, "Thalassa. A city of coral towers and glowing gardens, hidden for ten thousand years beneath the waves."),
                    (TIDE, "Surface heroes. You come to my kingdom uninvited, asking for the heart of our world. Why should I trust you?"),
                    (NOVA, "Because when the sun goes out, Queen Tidecaller, the oceans freeze too.")],
     chars=[("tide", 1250, "float", 1.2, -1), ("nova", 600, "float", 1.0, 1), ("echo", 380, "float", 0.9, 1)],
     fx=["bubbles", "light_rays"], part=None, cam="pull")
shot("ocean_battle", [(N, "Before the queen could answer, the shadows found them. Wraiths poured through the coral like ink."),
                      (VOLT, "Hold my bubble helmet. I've got this!"),
                      (N, "Volt raced through the gardens, a streak of lightning, pulling child after child to safety.")],
     chars=[("volt", 900, "run", 0.9, 1), ("wraith", 1400, "float", 0.8, -1), ("wraith", 1650, "float", 0.7, -1), ("tide", 400, "cast", 1.1, 1)],
     fx=["speedlines", "bubbles", "water_wave"], sfx="SHRAKOOM!", cam="shake")
shot("ocean_city", [(TIDE, "You risked your life for children who are not yours."),
                    (VOLT, "Kids are kids. Doesn't matter if they have gills."),
                    (TIDE, "Then the tide rises with you. Thalassa stands with the Vanguard.")],
     chars=[("tide", 1150, "stand", 1.2, -1), ("volt", 700, "stand", 0.9, 1)], fx=["bubbles", "light_rays"], cam="push")
shot("forest", [(N, "Their next stop was the Elder Grove, where Ironwood had been born from a single acorn, a thousand years before."),
                (ELDER, "Little sapling. You have brought friends. And you have brought a question."),
                (IRON, "Grandmother Tree. You were here the last time the dark came. How was it defeated?")],
     chars=[("iron", 900, "kneel", 1.4, 1)], fx=["elder_tree", "fireflies"], cam="push")
shot("forest", [(ELDER, "It was not defeated by strength. Strength only feeds it. It was outlasted. By a people who kept singing, even in the cold."),
                (ELDER, "The dark is hungry, sapling. But hope is a meal it cannot swallow.")],
     chars=[("iron", 900, "kneel", 1.4, 1), ("nova", 500, "stand", 1.0, 1)], fx=["elder_tree", "fireflies"], cam="pull")
shot("mountain", [(CINDER, "I can't control it. Every time I'm scared, the fire gets wild. At Halcyon, it nearly burned the escape ships."),
                  (NOVA, "Fire isn't your enemy, Cinder. Fear is. Breathe. Let it warm, not burn."),
                  (N, "And for the first time in a year, Cinder's flame burned steady and gold.")],
     chars=[("cinder", 700, "cast", 1.0, 1), ("nova", 1300, "stand", 1.0, -1)], fx=["fire_ring", "snow"], cam="push")
shot("campfire", [(VOLT, "Can I ask about Halcyon? Everyone gets weird when I do."),
                  (NOVA, "I had to choose which ship to reach first. I chose, and I've been asking myself every night if I chose wrong."),
                  (VOLT, "You saved two thousand people. My mom was on one of those ships.")],
     chars=[("volt", 650, "kneel", 0.9, 1), ("nova", 1250, "kneel", 1.0, -1)], fx=["campfire", "stars"], cam="push")
shot("campfire", [(N, "Nova had no words. She simply put her hand on the boy's shoulder, and the fire between them burned a little brighter."),
                  (IRON, "Even the oldest tree must be reminded why it grows."),
                  (SHADE, "Great. Now I have something in my eye. It's smoke. Definitely smoke.")],
     chars=[("volt", 650, "kneel", 0.9, 1), ("nova", 1000, "kneel", 1.0, -1), ("iron", 1550, "stand", 1.3, -1), ("shade", 300, "stand", 0.95, 1)],
     fx=["campfire", "stars"], cam="pull")
shot("alien_world", [(N, "On the fourth day, the Hollow King reached Veyra, a gentle world of singing forests, twelve light years from Earth."),
                     (KING, "Do not weep, little world. Your light was always going to end. I am only... quicker."),
                     (N, "And Veyra's sun went out like a candle.")],
     chars=[("king", 1200, "float", 2.4, -1)], fx=["sun_dying"], cam="pull", extra=2)
shot("refugees", [(N, "Ships full of refugees fled toward Earth. On every screen, people watched, and many began to lose hope."),
                  (N, "And with every heart that gave up, far above, the Hollow King grew larger.")],
     fx=["ships", "screens_crowd"], cam="pan")
shot("lab", [(ECHO, "Look at the graph. Despair across the planet is climbing. And as it climbs, he speeds up. He'll be here in two days, not three."),
             (CINDER, "Then we take the fight to his herald first, before he gets here."),
             (NOVA, "Agreed. Mourn is attacking Thalassa as we speak. Vanguard, move!")],
     chars=[("echo", 500, "stand", 1.0, 1), ("cinder", 1000, "stand", 1.0, -1), ("nova", 1450, "stand", 1.1, -1)], fx=["graph"], cam="shake")

# ---------------- ISSUE THREE: THE FALL
shot("ocean_battle", [(N, "Day five. Thalassa burned with cold black fire as Mourn tore at the Tide Engine."),
                      (TIDE, "Rise, my ocean!"),
                      (N, "A wall of water a hundred metres high crashed down on the wraiths.")],
     chars=[("tide", 600, "cast", 1.2, 1), ("mourn", 1400, "float", 1.4, -1), ("wraith", 1100, "float", 0.7, -1)],
     fx=["water_wave", "bubbles"], sfx="SPLA-DOOOM!", part="ISSUE THREE: THE FALL", cam="shake")
shot("ocean_battle", [(MOURN, "Water cannot drown a shadow, queen."),
                      (SHADE, "No. But a shadow can catch one."),
                      (N, "Shade slipped through the darkness itself and wrapped Mourn in chains of night.")],
     chars=[("shade", 800, "cast", 1.0, 1), ("mourn", 1300, "float", 1.4, -1)], fx=["shadow_chains"], sfx="SNIKT-SNAK!", cam="push")
shot("ocean_battle", [(NOVA, "Now! Everyone, together!"),
                      (N, "Fire from Cinder. Lightning from Volt. A fist of oak from Ironwood. A beam of pure light from Nova Ray. All at once, they struck.")],
     chars=[("nova", 400, "cast", 1.1, 1), ("cinder", 650, "cast", 1.0, 1), ("volt", 850, "run", 0.9, 1), ("iron", 1050, "punch", 1.3, 1), ("mourn", 1550, "fallen", 1.4, -1)],
     fx=["combo_beam", "impact"], sfx="KA-BLAAAM!", cam="shake", extra=2)
shot("ocean_city", [(MOURN, "You fools. You think you've won? I was only the knock at the door. Listen. He's here."),
                    (N, "Mourn crumbled into ash. And far above the waves, the daylight began to fade.")],
     chars=[("mourn", 1000, "fallen", 1.3, -1)], fx=["ash", "light_rays"], cam="pull")
shot("king_sky", [(N, "The Hollow King filled the sky over Solara. He was taller than mountains. His crown was made of dead black suns."),
                  (KING, "Earth. Such a bright little world. So many hearts already whispering, it's over. I heard every one of them.")],
     chars=[("king", 960, "float", 4.0, 0)], fx=["dark_sky", "crowd_small"], cam="pull", extra=3)
shot("king_sky", [(NOVA, "Everyone, hit him with everything!"),
                  (N, "The Vanguard struck with all their power. Fire. Lightning. Ocean. Light. And the Hollow King simply... breathed it in.")],
     chars=[("king", 1250, "float", 3.6, -1), ("nova", 350, "cast", 0.9, 1), ("cinder", 550, "cast", 0.8, 1), ("tide", 720, "cast", 0.8, 1)],
     fx=["combo_beam_absorb"], sfx="SHHHHLURRRP", cam="shake")
shot("king_sky", [(KING, "Thank you. Your anger tastes like summer."),
                  (N, "With one hand, the King swatted Ironwood from the sky. The giant oak shattered against the mountains, until only a single seed remained.")],
     chars=[("king", 1250, "cast", 3.6, -1), ("iron", 500, "fallen", 1.2, 1)], fx=["void_beam", "debris"], sfx="KRAAAKKK!", cam="shake", extra=2)
shot("ruins", [(N, "Echo's armour cracked. Cinder's fire went out. And Nova Ray fell from the sky like a falling star."),
               (N, "The sun of Earth dimmed to half its strength. Snow began to fall in summer.")],
     chars=[("nova", 960, "fallen", 1.1, 1), ("echo", 500, "kneel", 1.0, 1), ("cinder", 1400, "kneel", 1.0, -1)], fx=["snow", "embers"], cam="pull", extra=3)
shot("ruins", [(CINDER, "It's over. We gave him everything we had, and it just made him stronger."),
               (ECHO, "Ninety percent of the world thinks we've lost. And every one of them is feeding him."),
               (N, "That night was the darkest night the Earth had ever known.")],
     chars=[("cinder", 700, "kneel", 1.0, 1), ("echo", 1200, "kneel", 1.0, -1)], fx=["snow", "embers"], cam="push", extra=3)

# ---------------- ISSUE FOUR: LAST LIGHT
shot("shelter", [(N, "In a shelter beneath the city, Volt was handing out blankets when a little girl tugged at his sleeve."),
                 (GIRL, "I made you a drawing. It's all of you. You're winning in this one."),
                 (VOLT, "That's... really good. Why are we winning?"),
                 (GIRL, "Because you always get back up. That's what heroes do.")],
     chars=[("volt", 800, "kneel", 0.9, 1), ("girl", 1150, "stand", 0.7, -1)], fx=["drawing", "candles"], part="ISSUE FOUR: LAST LIGHT", cam="push")
shot("shelter", [(VOLT, "Wait. Wait wait wait. He eats despair. So what happens if nobody gives him any?"),
                 (N, "For the first time in two days, somebody on Earth smiled. And far above, the Hollow King flinched.")],
     chars=[("volt", 800, "stand", 0.9, 1), ("girl", 1150, "stand", 0.7, -1)], fx=["drawing", "candles", "light_burst_small"], cam="pull")
shot("world_run", [(N, "Volt ran. Faster than he had ever run. Lagos. Mumbai. Rio. Tokyo. Cairo. Paris. Every city, every village, every shelter."),
                   (VOLT, "Listen to me! He's not stronger than us. He's only as strong as our fear. Don't give it to him. Light a candle. Hold someone's hand. Get back up!")],
     chars=[("volt", 960, "run", 1.0, 1)], fx=["speedlines", "world_map"], sfx="VRRRRRMMM!", cam="pan", extra=2)
shot("lab", [(ECHO, "If Volt can spread the message, I can amplify it. I'll build a beacon that links every screen, every phone, every light on Earth into one signal."),
             (SHADE, "And I'll make sure the King doesn't see it coming. Shadows are my department."),
             (TIDE, "Thalassa's Tide Engine will power it. Every drop of it.")],
     chars=[("echo", 600, "cast", 1.0, 1), ("shade", 1100, "stand", 1.0, -1), ("tide", 1500, "stand", 1.1, -1)], fx=["screens", "beacon_build"], cam="push")
shot("lighthouse", [(N, "Volt found Nova at the lighthouse, sitting in the dark beside the broken lamp."),
                    (NOVA, "I failed again, Volt. Halcyon all over again. Maybe the world is better off without me pretending to be a light."),
                    (VOLT, "You taught me something at that campfire. You don't stop being a light because you flicker. You just get back up.")],
     chars=[("nova", 700, "kneel", 1.1, 1), ("volt", 1250, "stand", 0.95, -1)], fx=["sea_night", "snow"], cam="push", extra=2)
shot("lighthouse", [(NOVA, "At Halcyon, I thought being a hero meant saving everyone by myself. That was my mistake. Light isn't something you hold alone."),
                    (NOVA, "It's something you share."),
                    (N, "And with trembling hands, Nova Ray lit the lighthouse lamp once more.")],
     chars=[("nova", 760, "stand", 1.1, 1), ("volt", 1250, "stand", 0.95, -1)], fx=["sea_night", "lamp_on"], sfx="FWUMP", cam="pull", extra=2)
shot("forest", [(N, "In the Elder Grove, a single seed lay in the snow. Then a crack. Then a shoot of green."),
                (IRON, "Hello again, little world. I am smaller than before. But I am still growing.")],
     chars=[("iron_sapling", 960, "stand", 1.0, 0)], fx=["elder_tree", "fireflies", "sprout"], cam="push", extra=2)
shot("spire", [(NOVA, "Here's the plan. At sunrise on the seventh day, we stand at the Dawn Spire. Echo lights the beacon. And every person on Earth lights something at the same moment."),
               (CINDER, "And us?"),
               (NOVA, "We hold the line until the light arrives. Together. Nobody stands alone. Not ever again.")],
     chars=[("nova", 960, "stand", 1.1, 0), ("cinder", 600, "stand", 1.0, 1), ("echo", 1300, "stand", 1.0, -1), ("volt", 380, "stand", 0.9, 1), ("tide", 1550, "stand", 1.1, -1)],
     fx=["dawn_dim"], cam="pull", extra=2)
shot("king_sky", [(N, "The seventh morning. The sun was a dying ember. The Hollow King descended on the Dawn Spire."),
                  (KING, "Six little heroes and a sapling. Is this your army?"),
                  (NOVA, "No. This is our army.")],
     chars=[("king", 1300, "float", 3.8, -1), ("nova", 450, "float", 1.0, 1)], fx=["dark_sky", "crowd_small"], cam="push", extra=2)
shot("final_battle", [(CINDER, "Steady flame. Warm, not burn."),
                      (N, "Cinder raised a wall of golden fire. Tidecaller called the sea into a spinning shield. Shade wrapped the King's eyes in midnight.")],
     chars=[("cinder", 500, "cast", 1.0, 1), ("tide", 800, "cast", 1.0, 1), ("shade", 1100, "cast", 1.0, 1), ("king", 1600, "float", 2.8, -1)],
     fx=["fire_wall", "water_wave", "shadow_chains"], sfx="WHOOOOM!", cam="shake")
shot("final_battle", [(IRON, "Roots, hold!"),
                      (N, "From the earth, Ironwood's roots burst up and wound around the King's arms. Small, but stubborn. Like everything that grows.")],
     chars=[("iron_sapling", 600, "cast", 1.1, 1), ("king", 1350, "float", 3.0, -1)], fx=["roots", "debris"], sfx="KRRRNCH!", cam="shake")
shot("beacon", [(ECHO, "Beacon is live! Now, everybody! Now!"),
                (N, "And all across the world, people answered. Candles in Lagos. Lanterns in Hanoi. Phone screens in São Paulo. A child's flashlight in a shelter beneath Solara.")],
     chars=[("echo", 960, "cast", 1.1, 0)], fx=["beacon_on", "world_lights"], sfx="BWAAAAANG!", cam="pull", extra=3)
shot("world_lights", [(N, "Eight billion small lights. One by one, then all at once. A river of light rising from every corner of the Earth."),
                      (GIRL, "Get back up!"),
                      (N, "Millions of voices took up the cry. Get back up. Get back up.")],
     fx=["world_lights_big", "light_rivers"], cam="pull", extra=4)
shot("king_sky", [(KING, "No. No! This is not fear. What is this? It burns!"),
                  (N, "For the first time in ten thousand years, the Hollow King was starving.")],
     chars=[("king", 960, "float", 3.6, 0)], fx=["light_rivers", "cracks_king"], sfx="RRRAAAAGH!", cam="shake", extra=2)
shot("king_sky", [(KING, "Nova Ray. You know loss. You know what it is to fail. Give me your light, and I will spare the others."),
                  (NOVA, "You still don't understand. Light doesn't run out when you share it. It grows."),
                  (NOVA, "They gave me theirs. Now I'm giving it back.")],
     chars=[("king", 1300, "float", 3.4, -1), ("nova", 500, "float", 1.1, 1)], fx=["light_rivers"], cam="push", extra=2)
shot("climax", [(N, "Eight billion lights poured into Nova Ray. She blazed brighter, and brighter, until she was no longer a woman in the sky. She was a star."),
                (NOVA, "For Halcyon. For Veyra. For everyone who ever got back up!")],
     chars=[("nova", 760, "cast", 1.3, 1), ("king", 1450, "float", 3.2, -1)], fx=["nova_star", "mega_beam"], sfx="KA-THOOOOOOM!", cam="shake", extra=4)
shot("climax_white", [(N, "The light struck the crown of dead suns, and one by one, the black suns cracked open, and inside each of them, something began to glow again.")],
     fx=["white_flash", "suns_relit"], sfx="", cam="pull", extra=4)
shot("guardian", [(N, "Where the Hollow King had been, there floated only an old, tired guardian named Oren, weeping."),
                  (KING, "I remember now. I was supposed to protect the light. Not consume it. I was so afraid of losing it, I forgot how to share it."),
                  (NOVA, "Then it's not too late to remember.")],
     chars=[("guardian", 1150, "float", 1.4, -1), ("nova", 650, "float", 1.1, 1)], fx=["soft_glow", "stars"], cam="push", extra=3)
shot("sunrise", [(N, "Oren rose into the sky and became a new star, warm and gold, keeping watch over the edge of the galaxy."),
                 (N, "And on Earth, the sun burned bright again. The snow melted. And the seventh morning finally came.")],
     chars=[("nova", 960, "float", 1.0, 0)], fx=["sunrise_full", "birds"], cam="pull", extra=4)

# ---------------- EPILOGUE
shot("city_rebuild", [(N, "In the weeks that followed, Solara was rebuilt. The refugees of Veyra were welcomed as neighbours, and their singing forests were planted in the city parks.")],
     chars=[("iron_sapling", 400, "stand", 1.1, 1), ("volt", 900, "run", 0.9, 1), ("tide", 1400, "stand", 1.0, -1)], fx=["birds", "cranes"], part="EPILOGUE", cam="pan", extra=2)
shot("hq", [(NOVA, "Queen Tidecaller. Shade. The Vanguard would be honoured if you'd make it official."),
            (SHADE, "Fine. But I'm keeping the curtains."),
            (TIDE, "The tide rises with you. Always.")],
     chars=[("nova", 960, "stand", 1.1, 0), ("shade", 500, "stand", 1.0, 1), ("tide", 1400, "stand", 1.1, -1), ("echo", 250, "stand", 1.0, 1), ("cinder", 1650, "stand", 1.0, -1)],
     fx=["confetti"], cam="pull", extra=2)
shot("shelter", [(GIRL, "Volt! I drew a new one. This time there are eight billion heroes in it."),
                 (VOLT, "That's the best one yet. You got everybody.")],
     chars=[("volt", 800, "kneel", 0.9, 1), ("girl", 1150, "stand", 0.7, -1)], fx=["drawing", "candles"], cam="push", extra=2)
shot("lighthouse", [(N, "And every night, at the edge of the world, a lighthouse shines. Not to remember the ships that were lost. But to guide every ship that is still coming home."),
                    (NOVA, "Light is something you share.")],
     chars=[("nova", 760, "stand", 1.1, 1)], fx=["sea_night", "lamp_on", "stars"], cam="pull", extra=4)
shot("end_title", [], part="END")

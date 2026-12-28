#!/usr/bin/env python3
"""Generate Village Quests' mod menu icon: a librarian with something to ask, and the book it goes in.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""

from icon_scene import SKY, VILLAGER, Scene, bright, grass, vanilla, villager_skin

MOD = "village-quests-justfatlard"
GOLD, GOLD_LIT = (255, 206, 60), (255, 238, 150)
# The exclamation mark's stroke and dot, top and bottom.
MARK = ((13, 39), (47, 57))


def main():
    scene = Scene(30, 64, 96, SKY, (1, 0, 1))
    scene.ground(2, *grass())
    scene.begin()
    scene.creature(1, 0, 1, 25, 1.0, bright(villager_skin("librarian"), 1.12), VILLAGER)
    scene.outline()
    scene.rim()
    for top, bottom in MARK:
        scene.rectangle(99, top, 109, bottom, GOLD, border=2)
        scene.rectangle(99, top, 102, bottom, GOLD_LIT)
    scene.sprite(vanilla("item/writable_book"), 2, 70, 2)
    scene.save(MOD)


if __name__ == "__main__":
    main()

# ChristmasSeason example resource pack

Simple placeholder looks for every option of the plugin. Copy the folders you need into your
server resource pack, or zip this folder (`pack.mcmeta` and `assets` at the top level) and use it
as it is. Resource formats 97 to 104 (Minecraft 26.3 and 26.4).

| File | Used by |
|------|---------|
| `assets/christmasseason/items/wichtel_head.json` | Wichtel head with hat, nose and beard |
| `ov_26_4/assets/christmasseason/models/item/wichtel_head.json` | Wichtel head size on Minecraft 26.4 |
| `assets/christmasseason/equipment/wichtel.json` + `textures/entity/equipment/*/wichtel.png` | Wichtel outfit (`humanoid_baby` is the layer baby zombies use) |
| `assets/christmasseason/items/elf.json`, `elf_wing.json` | Elf model and its wing |
| `assets/christmasseason/items/snowman.json` | Snowman model |
| `assets/christmasseason/items/gift.json` | Gift model (`model` mode), also the gift item icon |
| `assets/minecraft/textures/entity/chest/trapped*.png` | Gifts in `trapped_chest` mode (changes every trapped chest) |
| `assets/christmasseason/items/gingerbread.json`, `candy_cane.json` | Decoration items |

## Matching configuration

`mobs.yml`:

```yaml
wichtel:
  appearance:
    mode: model
    model: "christmasseason:wichtel_head"
    hideZombie: false
    outfit:
      equipment: "christmasseason:wichtel"
elves:
  appearance:
    mode: model
    model: "christmasseason:elf"
    bob: 0.08
    wings:
      model: "christmasseason:elf_wing"
snowmen:
  appearance:
    mode: model
    model: "christmasseason:snowman"
```

`config.yml`:

```yaml
decoration:
  models:
    COOKIE: "christmasseason:gingerbread"
    MELON_SLICE: "christmasseason:candy_cane"   # add MELON_SLICE to decoration.drops
gifts:
  appearance:
    mode: model               # or trapped_chest
    model: "christmasseason:gift"
    scale: 1.01
```

## Notes

- The front of a model is its north side.
- Decoration items with a model cannot be placed. The candy cane sits on `MELON_SLICE`, so it
  is edible; add `MELON_SLICE:3` to `decoration.drops`.
- Head slot items are drawn at adult size: 16 model units are 10 pixels, the baby zombie head
  is 6 pixels wide.
- Minecraft 26.4 draws head slot items on baby zombies at 75 %. The overlay `ov_26_4` (format
  104 only) gives `wichtel_head` a `display.head` that scales it back up, so it looks the same
  on 26.3 and 26.4.
- Model UVs always use a 0–16 scale, whatever the size of the texture.

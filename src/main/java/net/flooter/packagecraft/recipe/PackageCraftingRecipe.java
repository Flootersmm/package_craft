package net.flooter.packagecraft.recipe;

import agency.highlysuspect.packages.craftful.junk.PackageContainer;
import agency.highlysuspect.packages.craftful.junk.PackageStyle;
import java.util.Optional;
import net.flooter.packagecraft.PackageCraftMod;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;

public class PackageCraftingRecipe extends CustomRecipe {

  private static final ResourceLocation PACKAGE_ID =
      new ResourceLocation("packages", "package"); // namespace:item
  private static final PackageStyle DEFAULT_STYLE =
      new PackageStyle(
          Blocks.OAK_PLANKS, Blocks.OAK_PLANKS, null); // else output package has no texture

  public PackageCraftingRecipe(ResourceLocation id, CraftingBookCategory category) {
    super(id, category);
  }

  /**
   * Check recipe every time crafting grid changes
   *
   * <p>Fast (I think) and pure, because crafting responsiveness suffers otherwise
   */
  @Override
  public boolean matches(CraftingContainer container, Level level) {
    boolean hasAny = false;
    for (int i = 0; i < container.getContainerSize(); i++) {
      ItemStack stack = container.getItem(i);
      if (stack.isEmpty()) continue;

      // we only accept recipes where everything is a package
      // you cannot mix raw ingredients in
      if (!isPackage(stack)) return false;

      // package itemstack in computation only mode, we can't do anything complicated but it's
      // faster and simpler
      PackageContainer pkg = PackageContainer.fromItemStack(stack, true);

      if (pkg == null || pkg.getFilterStack().isEmpty() || pkg.getCount() <= 0) return false;

      // a real, non-empty package exists
      hasAny = true;
    }

    // no slot is valid
    if (!hasAny) return false;

    // a fake crafting grid with the underlying recipe
    // this is important, check the method
    CraftingContainer pkg_container = createCraftingContainer(container);
    Optional<CraftingRecipe> match =
        level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, pkg_container, level);

    // if the package contains a package etc we break out, no recursion
    return match.map(r -> !(r instanceof PackageCraftingRecipe)).orElse(false);
  }

  /**
   * Takes a crafting recipe and creates the output FOR A PREVIEW
   *
   * <p>Does not consume items, that's done by mc
   */
  @Override
  public ItemStack assemble(CraftingContainer container, RegistryAccess access) {
    // use the server's recipes
    var server = ServerLifecycleHooks.getCurrentServer();
    if (server == null) return ItemStack.EMPTY;

    // find minimum package count over every slot
    // also grab package style from first package
    int minCount = Integer.MAX_VALUE; // NOTE: i don't like using this as a sentinel, maybe adt
    PackageStyle style = null;
    for (int i = 0; i < container.getContainerSize(); i++) {
      ItemStack stack = container.getItem(i);

      if (stack.isEmpty()) continue;

      PackageContainer pkg = PackageContainer.fromItemStack(stack, true);
      if (pkg == null) continue;

      minCount = Math.min(minCount, pkg.getCount());

      if (style == null) {
        PackageStyle s = PackageStyle.fromItemStack(stack);

        // in testing, a textureless package existed because of a mistake
        // if it all goes horribly wrong it's possible to have no texture
        if (s != null && s != PackageStyle.ERROR_LOL) style = s;
      }
    }

    if (minCount == Integer.MAX_VALUE || minCount <= 0) return ItemStack.EMPTY;

    // a fake crafting grid with the underlying recipe
    // this is important, check the method
    CraftingContainer pkg_container = createCraftingContainer(container);
    Optional<CraftingRecipe> match =
        server
            .getRecipeManager()
            .getRecipeFor(RecipeType.CRAFTING, pkg_container, server.overworld());

    if (match.isEmpty()) return ItemStack.EMPTY; // invalid recipe

    // what does the recipe create?
    ItemStack output = match.get().assemble(pkg_container, access);
    if (output.isEmpty()) return ItemStack.EMPTY; // invalid recipe

    // it's possible to exceed 512 items, like 64 ingots -> nuggets
    // in that case we floor so we never exceed 512
    int runs = capToPackageCapacity(minCount, output);

    // a single package containing the result, with inherited style
    return wrapInPackage(
        output.copyWithCount(1), runs * output.getCount(), style != null ? style : DEFAULT_STYLE);
  }

  /**
   * Returns leftover packages to the crafting grid.
   *
   * <p>Accounts for both mismatched input counts and the output package capacity cap
   *
   * <p>Called when the player actually takes the crafting result
   */
  @Override
  public NonNullList<ItemStack> getRemainingItems(CraftingContainer container) {
    // find raw minimum count
    int minCount = Integer.MAX_VALUE;
    for (int i = 0; i < container.getContainerSize(); i++) {
      ItemStack stack = container.getItem(i);
      if (stack.isEmpty()) continue;

      PackageContainer pkg = PackageContainer.fromItemStack(stack, true);
      if (pkg != null) minCount = Math.min(minCount, pkg.getCount());
    }

    // by default we assume nothing remaining (probable with automations)
    NonNullList<ItemStack> remaining =
        NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
    if (minCount == Integer.MAX_VALUE) return remaining;

    // apply same capacity cap from `assemble()`, so we consume the same amount
    int consumed = effectiveMinCount(container, minCount);
    for (int i = 0; i < container.getContainerSize(); i++) {
      ItemStack stack = container.getItem(i);
      if (stack.isEmpty()) continue;

      PackageContainer pkg = PackageContainer.fromItemStack(stack, true);
      if (pkg == null) continue;

      // if we have something remaining then we put it back
      int leftover = pkg.getCount() - consumed;
      if (leftover > 0) {
        PackageStyle s = PackageStyle.fromItemStack(stack);
        remaining.set(
            i,
            wrapInPackage(
                pkg.getFilterStack().copyWithCount(1),
                leftover,
                (s != null && s != PackageStyle.ERROR_LOL) ? s : DEFAULT_STYLE));
      }
    }

    return remaining;
  }

  /** Called by mc when crafting, excludes package crafting from inventory crafing */
  @Override
  public boolean canCraftInDimensions(int w, int h) {
    return w * h >= 2;
  }

  /** Report that we own the recipes */
  @Override
  public RecipeSerializer<?> getSerializer() {
    return PackageCraftMod.PACKAGE_CRAFTING.get();
  }

  /** Check if an itemstack is a package */
  private static boolean isPackage(ItemStack stack) {
    Item pkg = ForgeRegistries.ITEMS.getValue(PACKAGE_ID);
    return pkg != null && stack.is(pkg);
  }

  /**
   * Creates a `CraftingContainer` with slots containing one item extracted from package
   *
   * <p>This is the underlying recipe made by the packages
   */
  private static CraftingContainer createCraftingContainer(CraftingContainer original) {
    // it's crazy that we can override on instantiation wtf
    AbstractContainerMenu dummy =
        new AbstractContainerMenu(null, -1) {

          // menu is never shown so this isn't possible
          @Override
          public ItemStack quickMoveStack(Player p, int i) {
            return ItemStack.EMPTY;
          }

          // is the gui valid? we don't have one idc
          @Override
          public boolean stillValid(Player p) {
            return false;
          }

          // no gui, no slots
          @Override
          public void slotsChanged(Container c) {}
        };

    // make specifically a temporary, abstract crafting container for underlying recipe
    TransientCraftingContainer pkg_container =
        new TransientCraftingContainer(dummy, original.getWidth(), original.getHeight());
    for (int i = 0; i < original.getContainerSize(); i++) {
      ItemStack stack = original.getItem(i);
      if (!stack.isEmpty()) {
        PackageContainer pkg = PackageContainer.fromItemStack(stack, true);
        // get a single item from a package to match recipe, no need to do more
        if (pkg != null) pkg_container.setItem(i, pkg.getFilterStack().copyWithCount(1));
      }
    }

    return pkg_container;
  }

  /** Ensure that a package isn't created with more than its capacity of items */
  private static int capToPackageCapacity(int runs, ItemStack result) {
    if (result.isEmpty() || runs <= 0) return runs;
    int maxCapacity =
        new PackageContainer().maxStackAmountAllowed(result) * PackageContainer.SLOT_COUNT;
    // floor result to exclude the last craft that would push us beyond max cap
    return Math.max(1, Math.min(runs, maxCapacity / result.getCount()));
  }

  /** Gets recipe output amount with capacity cap applied */
  private static int effectiveMinCount(CraftingContainer container, int minCount) {
    // use the server's recipes
    var server = ServerLifecycleHooks.getCurrentServer();
    if (server == null) return minCount;

    CraftingContainer pkg_container = createCraftingContainer(container);
    return server
        .getRecipeManager()
        .getRecipeFor(RecipeType.CRAFTING, pkg_container, server.overworld())
        .map(r -> capToPackageCapacity(minCount, r.getResultItem(server.registryAccess())))
        .orElse(minCount);
  }

  /**
   * Wrap an ItemStack in a package with count and style
   *
   * <p>This is all stored in NBT so we write it manually
   *
   * <pre>
   *  tag
   *     BlockEntityTag
   *        PackageContents
   *            stack: { id, Count: byte, tag }
   *            realCount: int
   * </pre>
   */
  private static ItemStack wrapInPackage(ItemStack contentType, int count, PackageStyle style) {
    // https://github.com/quat1024/mods/blob/2f0c5d26d8154789d1ef8464c606509cb5c7e1c2/vanilla/src/packages1_20_1/java/agency/highlysuspect/packages/craftful/junk/PackageContainer.java#L378

    Item packageItem = ForgeRegistries.ITEMS.getValue(PACKAGE_ID);
    if (packageItem == null) return ItemStack.EMPTY;

    ItemStack pkg = new ItemStack(packageItem);
    CompoundTag stackTag = contentType.save(new CompoundTag()); // id, count, tag
    stackTag.putByte(
        "Count", (byte) 1); // count is unread because it cannot store 512, realCount is used
    CompoundTag contents = new CompoundTag();
    contents.put("stack", stackTag);
    contents.putInt("realCount", count);
    CompoundTag blockEntityTag = new CompoundTag();
    blockEntityTag.put("PackageContents", contents);
    pkg.getOrCreateTag().put("BlockEntityTag", blockEntityTag);
    style.writeToStackTag(pkg);
    return pkg;
  }
}

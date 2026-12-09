package com.example.stickmen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class StickmanEntity extends PathfinderMob {
    public static final String[] NAMES = {"Фиолет", "Бирюза", "Роза", "Снежок"};

    /** Значки кирок для облачка мыслей, номера 100, 101, 102. */
    public static final Item[] PICKAXES = {Ids.item("wooden_pickaxe"), Ids.item("stone_pickaxe"), Ids.item("iron_pickaxe")};

    private static final EntityDataAccessor<Integer> GESTURE =
            SynchedEntityData.defineId(StickmanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(StickmanEntity.class, EntityDataSerializers.INT);

    private enum Task { NONE, WOOD, STONE, COAL, IRON, COPPER, GOLD, DIAMOND, REDSTONE, LAPIS, EMERALD, COLLECT, GIVE, FIGHT, BUILD }

    private final SimpleContainer inventory = new SimpleContainer(27) {
        @Override
        public boolean stillValid(Player player) {
            return StickmanEntity.this.isAlive() && player.distanceToSqr(StickmanEntity.this) < 64;
        }
    };
    private Task task = Task.NONE;
    private int done;
    private int taskTicks;
    private int limit = 8;
    private final Deque<Script.Command> queue = new ArrayDeque<>();
    private Player boss;

    private static final EntityDataAccessor<String> NEEDS =
            SynchedEntityData.defineId(StickmanEntity.class, EntityDataSerializers.STRING);

    private static final EntityDataAccessor<Boolean> DOWNED =
            SynchedEntityData.defineId(StickmanEntity.class, EntityDataSerializers.BOOLEAN);

    private BlockPos buildOrigin;
    private Direction buildDirection = Direction.NORTH;
    private int buildStep;
    private boolean paid;

    private static final EntityDataAccessor<Integer> FOOD =
            SynchedEntityData.defineId(StickmanEntity.class, EntityDataSerializers.INT);
    /** 0 ничего, 1 ест, 2 натягивает лук, 3 щит поднят. */
    private static final EntityDataAccessor<Integer> ARM =
            SynchedEntityData.defineId(StickmanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WANTS_FOOD =
            SynchedEntityData.defineId(StickmanEntity.class, EntityDataSerializers.BOOLEAN);
    /** Облачко мыслей, когда голодный и еды нет: значки 200, 201, 202. */
    public static final Item[] FOODS = {Ids.item("bread"), Ids.item("cooked_beef"), Ids.item("cooked_porkchop")};
    private static final String FOOD_THOUGHT = "200:;201:;202:;";
    private static final java.util.Set<String> BAD_FOOD = java.util.Set.of(
            "rotten_flesh", "spider_eye", "poisonous_potato", "pufferfish", "chorus_fruit",
            "suspicious_stew", "chicken");

    private float saturation = 5F;
    private float exhaustion;
    private int healTimer;
    private boolean needsFood;
    private int eatTicks;
    private boolean eatingGold;
    private int goldCooldown;
    private int drawTicks;
    private int shotCooldown;
    private Boolean rangedMode;
    private boolean shieldUp;

    private UUID owner;
    private boolean following = true;
    private int gestureTicks;

    public StickmanEntity(EntityType<? extends StickmanEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.MINING_EFFICIENCY);
    }

    private static final EntityDataAccessor<Boolean> SWINGING =
            SynchedEntityData.defineId(StickmanEntity.class, EntityDataSerializers.BOOLEAN);
    private int swingTicks;

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GESTURE, 0);
        builder.define(VARIANT, 0);
        builder.define(NEEDS, "");
        builder.define(DOWNED, false);
        builder.define(SWINGING, false);
        builder.define(FOOD, 20);
        builder.define(ARM, 0);
        builder.define(WANTS_FOOD, false);
    }

    /** Взмах рукой при работе и в бою. */
    private void swingArm() {
        swingTicks = 8;
        entityData.set(SWINGING, true);
    }

    public boolean isArmSwinging() {
        return entityData.get(SWINGING);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new HungerGoal());
        goalSelector.addGoal(2, new WorkGoal());
        goalSelector.addGoal(3, new FollowPlayerGoal());
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    public void setup(Player player, int variant) {
        owner = player.getUUID();
        entityData.set(VARIANT, variant);
        setCustomName(Component.literal(NAMES[variant]));
        setCustomNameVisible(true);
        setPersistenceRequired();
        setDropChance(EquipmentSlot.MAINHAND, 0); // роняем сами в dropEquipment
        setDropChance(EquipmentSlot.OFFHAND, 0);
    }

    public boolean belongsTo(Player player) {
        return player.getUUID().equals(owner);
    }

    public int variant() {
        return Math.floorMod(entityData.get(VARIANT), NAMES.length);
    }

    public String stickName() {
        return NAMES[variant()];
    }

    public int food() {
        return entityData.get(FOOD);
    }

    public int arm() {
        return entityData.get(ARM);
    }

    private void setFood(int value) {
        entityData.set(FOOD, Math.max(0, Math.min(20, value)));
    }

    public Gesture gesture() {
        return Gesture.values()[Math.floorMod(entityData.get(GESTURE), Gesture.values().length)];
    }

    private void play(Gesture gesture, int ticks) {
        entityData.set(GESTURE, gesture.ordinal());
        gestureTicks = ticks;
    }

    /** Новый код заменяет старый. */
    public void run(List<Script.Command> commands, Player player) {
        queue.clear();
        queue.addAll(commands);
        boss = player;
        task = Task.NONE;
        entityData.set(NEEDS, "");
        gestureTicks = 0;
        entityData.set(GESTURE, 0);
    }

    private void react(String intent, Player player) {
        getLookControl().setLookAt(player, 30F, 30F);
        // новое задание или команда отменяет старое
        if (!intent.equals("UNKNOWN")) task = Task.NONE;
        switch (intent) {
            case "WOOD", "STONE", "COAL", "IRON", "COPPER", "GOLD", "DIAMOND", "REDSTONE", "LAPIS", "EMERALD", "COLLECT", "GIVE", "FIGHT", "BUILD" -> {
                if (intent.equals("BUILD") && !paid) buildOrigin = null; // новое место
                task = Task.valueOf(intent);
                done = 0;
                taskTicks = 0;
                play(Gesture.NOD, 20);
            }
            case "FOLLOW" -> { following = true; play(Gesture.NOD, 30); }
            case "STAY" -> { following = false; getNavigation().stop(); play(Gesture.NOD, 30); }
            case "UNKNOWN" -> play(Gesture.SHRUG, 40);
            case "SIT" -> { following = false; getNavigation().stop(); play(Gesture.SIT, 200); }
            default -> play(Gesture.valueOf(intent), 70);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide()) return;
        if (swingTicks > 0 && --swingTicks == 0) entityData.set(SWINGING, false);
        if (isDowned()) {
            clearFire();
            return;
        }
        tickHunger();
        tickEating();
        tickCombatGear();
        int arm = eatTicks > 0 ? 1
                : isUsingItem() && getUsedItemHand() == InteractionHand.MAIN_HAND ? 2
                : shieldUp && isUsingItem() ? 3 : 0;
        if (entityData.get(ARM) != arm) entityData.set(ARM, arm);
        // подбирают вещи только во время работы, чтобы не забирать ваши
        if (task != Task.NONE && task != Task.GIVE && tickCount % 5 == 0) pickUp();
        if (gestureTicks > 0 && --gestureTicks == 0) entityData.set(GESTURE, 0);
        // следующая строка кода, когда предыдущая закончена
        if (task == Task.NONE && gestureTicks == 0 && !queue.isEmpty()) {
            Script.Command next = queue.poll();
            limit = next.amount();
            react(next.name(), boss);
        }
        if (gesture() == Gesture.JUMP && onGround()) getJumpControl().jump();
    }

    /** Что сейчас в облачке мыслей: "номер:сколько;..." */
    public String needsText() {
        return entityData.get(WANTS_FOOD) ? FOOD_THOUGHT : entityData.get(NEEDS);
    }

    // ---------- голод и здоровье, как у игрока ----------

    private static boolean isGolden(ItemStack stack) {
        return stack.is(Ids.item("golden_apple")) || stack.is(Ids.item("enchanted_golden_apple"));
    }

    /** Сколько единиц голода даёт еда; золотые яблоки и вредная еда не считаются. */
    private static int nutrition(ItemStack stack) {
        if (stack.isEmpty() || isGolden(stack)) return 0;
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food == null) return 0;
        if (BAD_FOOD.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())) return 0;
        return Math.max(1, food.nutrition());
    }

    private List<ItemStack> allItems() {
        List<ItemStack> list = new java.util.ArrayList<>();
        list.add(getMainHandItem());
        list.add(getOffhandItem());
        for (int i = 0; i < inventory.getContainerSize(); i++) list.add(inventory.getItem(i));
        return list;
    }

    private ItemStack find(java.util.function.Predicate<ItemStack> test) {
        for (ItemStack stack : allItems()) if (!stack.isEmpty() && test.test(stack)) return stack;
        return null;
    }

    private ItemStack findFood() {
        ItemStack best = null;
        for (ItemStack stack : allItems()) {
            if (nutrition(stack) > 0 && (best == null || nutrition(stack) > nutrition(best))) best = stack;
        }
        return best;
    }

    private void tickHunger() {
        exhaustion += 0.0012F;
        if (exhaustion >= 4F) {
            exhaustion -= 4F;
            if (saturation > 0F) saturation = Math.max(0F, saturation - 1F);
            else setFood(food() - 1);
        }
        int food = food();
        if (food >= 18 && getHealth() < getMaxHealth()) {
            if (++healTimer >= 80) {
                healTimer = 0;
                heal(1F);
                exhaustion += 6F;
            }
        } else if (food <= 0) {
            // голодание: до половины сердца, как на обычной сложности
            if (++healTimer >= 80) {
                healTimer = 0;
                if (getHealth() > 1F) hurtServer((ServerLevel) level(), damageSources().generic(), 1F);
            }
        } else {
            healTimer = 0;
        }
        if (food < 10) needsFood = true;
        boolean hasFood = findFood() != null;
        if (needsFood && (food >= 18 || (food >= 10 && !hasFood))) needsFood = false;
        boolean wants = needsFood && !hasFood;
        if (entityData.get(WANTS_FOOD) != wants) entityData.set(WANTS_FOOD, wants);
    }

    private Monster nearestEnemy(double range) {
        Monster best = null;
        for (Monster m : level().getEntitiesOfClass(Monster.class, getBoundingBox().inflate(range),
                e -> e.isAlive() && hasLineOfSight(e))) {
            if (best == null || distanceToSqr(m) < distanceToSqr(best)) best = m;
        }
        return best;
    }

    private void tickEating() {
        if (eatTicks > 0) {
            getNavigation().stop();
            if (eatTicks % 4 == 0) playSound(Ids.sound("entity.generic.eat"), 0.5F, 1F);
            if (--eatTicks == 0) finishEating();
            return;
        }
        if (drawTicks > 0) return;
        if (goldCooldown > 0) goldCooldown--;
        if (tickCount % 20 == 0 && getHealth() <= 13F && goldCooldown == 0) {
            ItemStack gold = find(StickmanEntity::isGolden);
            if (gold != null) {
                goldCooldown = 200; // не всегда: при отказе думают ещё 10 секунд
                if (getRandom().nextFloat() < 0.5F) {
                    beginEating(gold, true);
                    return;
                }
            }
        }
        if (needsFood && tickCount % 10 == 0 && nearestEnemy(8) == null) {
            ItemStack food = findFood();
            if (food != null) beginEating(food, false);
        }
    }

    private void beginEating(ItemStack stack, boolean gold) {
        if (stack != getMainHandItem()) equip(stack);
        ItemStack hand = getMainHandItem();
        if (gold ? !isGolden(hand) : nutrition(hand) <= 0) return;
        stopUsing();
        eatTicks = 32;
        eatingGold = gold;
    }

    private void finishEating() {
        ItemStack hand = getMainHandItem();
        if (eatingGold && isGolden(hand)) {
            boolean enchanted = hand.is(Ids.item("enchanted_golden_apple"));
            addEffect(new MobEffectInstance(MobEffects.REGENERATION, enchanted ? 400 : 100, 1));
            addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, enchanted ? 3 : 0));
            if (enchanted) {
                addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 6000, 0));
                addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 6000, 0));
            }
            hand.shrink(1);
        } else if (!eatingGold && nutrition(hand) > 0) {
            FoodProperties food = hand.get(DataComponents.FOOD);
            setFood(food() + nutrition(hand));
            saturation = Math.min(food(), saturation + food.saturation());
            hand.shrink(1);
        }
        playSound(Ids.sound("entity.player.burp"), 0.4F, 1F);
    }

    // ---------- щит, тотем, лук ----------

    private void equipOffhand(ItemStack wanted) {
        if (getOffhandItem() == wanted) return;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i) != wanted) continue;
            ItemStack old = getOffhandItem();
            setItemSlot(EquipmentSlot.OFFHAND, inventory.removeItemNoUpdate(i));
            inventory.setItem(i, old);
            return;
        }
    }

    private void stopUsing() {
        if (isUsingItem()) stopUsingItem();
        drawTicks = 0;
        shieldUp = false;
    }

    private void tickCombatGear() {
        if (tickCount % 5 != 0 || eatTicks > 0 || drawTicks > 0) return;
        Monster threat = nearestEnemy(10);
        boolean ranged = task == Task.FIGHT && Boolean.TRUE.equals(rangedMode);
        boolean want = threat != null && (!ranged || distanceToSqr(threat) < 30);
        ItemStack shield = want ? find(s -> s.is(Ids.item("shield"))) : null;
        if (shield != null) {
            equipOffhand(shield);
            if (!isUsingItem() && getOffhandItem().is(Ids.item("shield"))) {
                startUsingItem(InteractionHand.OFF_HAND);
                shieldUp = true;
            }
        } else if (shieldUp) {
            if (isUsingItem() && getUsedItemHand() == InteractionHand.OFF_HAND) stopUsingItem();
            shieldUp = false;
        }
    }

    /** Тотем бессмертия спасает от смертельного удара. */
    private boolean tryTotem() {
        ItemStack totem = find(s -> s.is(Ids.item("totem_of_undying")));
        if (totem == null) return false;
        totem.shrink(1);
        setHealth(1F);
        removeAllEffects();
        addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
        addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
        addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));
        level().broadcastEntityEvent(this, (byte) 35);
        return true;
    }

    private ItemStack findRanged() {
        if (find(s -> s.is(Ids.itemTag("arrows"))) == null) return null;
        return find(s -> s.is(Ids.item("bow")) || s.is(Ids.item("crossbow")));
    }

    private List<StickmanEntity> team() {
        return level().getEntitiesOfClass(StickmanEntity.class, getBoundingBox().inflate(32),
                s -> s.isAlive() && !s.isDowned() && owner != null && owner.equals(s.owner));
    }

    private String missingMaterials() {
        StringBuilder missing = new StringBuilder();
        var needs = House.needs();
        for (int n = 0; n < needs.size(); n++) {
            int have = 0;
            for (StickmanEntity s : team()) {
                for (int i = 0; i < s.inventory.getContainerSize(); i++) {
                    ItemStack stack = s.inventory.getItem(i);
                    if (needs.get(n).matches().test(stack)) have += stack.getCount();
                }
            }
            if (have < needs.get(n).count()) missing.append(n).append(':').append(needs.get(n).count() - have).append(';');
        }
        return missing.toString();
    }

    private void takeMaterials() {
        for (House.Need need : House.needs()) {
            int left = need.count();
            for (StickmanEntity s : team()) {
                for (int i = 0; i < s.inventory.getContainerSize() && left > 0; i++) {
                    ItemStack stack = s.inventory.getItem(i);
                    if (!need.matches().test(stack)) continue;
                    left -= s.inventory.removeItem(i, Math.min(left, stack.getCount())).getCount();
                }
            }
        }
        ItemStack bucket = inventory.addItem(new ItemStack(Ids.item("bucket")));
        if (!bucket.isEmpty()) spawnAtLocation((ServerLevel) level(), bucket);
    }

    /** Площадка должна быть пустой и стоять на ровной земле. */
    private boolean siteIsFree(House house) {
        for (int x = -1; x <= 7; x++) {
            for (int z = 0; z <= 6; z++) {
                for (int y = 0; y <= 10; y++) {
                    BlockState state = level().getBlockState(house.at(x, y, z));
                    if (!state.canBeReplaced() && !state.is(Ids.blockTag("flowers"))) return false;
                }
                if (x >= 0 && x <= 6 && z <= 5 && !level().getBlockState(house.at(x, -1, z)).is(Ids.blockTag("supports_vegetation"))) {
                    return false;
                }
            }
        }
        return true;
    }

    private void pickUp() {
        for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(1.5, 1, 1.5),
                i -> i.isAlive() && !i.hasPickUpDelay())) {
            ItemStack rest = inventory.addItem(item.getItem().copy());
            if (rest.isEmpty()) item.discard();
            else item.setItem(rest);
        }
    }

    public boolean isDowned() {
        return entityData.get(DOWNED);
    }

    /** Вместо смерти остаётся тело со всеми вещами в карманах. */
    @Override
    public void die(DamageSource source) {
        // пустота и /kill убивают по-настоящему, тогда вещи выпадают
        if (level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            super.die(source);
            return;
        }
        setHealth(1);
        entityData.set(DOWNED, true);
        entityData.set(GESTURE, 0);
        entityData.set(NEEDS, "");
        gestureTicks = 0;
        task = Task.NONE;
        queue.clear();
        stopUsing();
        eatTicks = 0;
        needsFood = false;
        entityData.set(WANTS_FOOD, false);
        getNavigation().stop();
        setTarget(null);
        Player player = owner == null ? null : level().getPlayerByUUID(owner);
        if (player != null) {
            player.sendSystemMessage(Component.literal(stickName() + " погиб: "
                    + blockPosition().toShortString() + ". Нужна возрождалка стиков."));
        }
    }

    private void wakeUp() {
        entityData.set(DOWNED, false);
        setHealth(getMaxHealth());
        playSound(Ids.sound("item.totem.use"), 0.6F, 1.4F);
        ((ServerLevel) level()).sendParticles(ParticleTypes.END_ROD,
                getX(), getY() + 1, getZ(), 40, 0.3, 0.8, 0.3, 0.05);
        play(Gesture.CHEER, 60);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (isDowned() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && getHealth() + getAbsorptionAmount() - amount <= 0F && tryTotem()) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    @Override
    protected boolean isImmobile() {
        return isDowned() || super.isImmobile();
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return !isDowned() && super.canBeSeenAsEnemy();
    }

    @Override
    public boolean isPushable() {
        return !isDowned() && super.isPushable();
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return isDowned() ? EntityDimensions.fixed(1.0F, 0.4F) : super.getDefaultDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (DOWNED.equals(key)) refreshDimensions();
        super.onSyncedDataUpdated(key);
    }

    private int lastToolSlot() {
        for (int i = inventory.getContainerSize() - 1; i >= 0; i--) {
            if (isTool(inventory.getItem(i))) return i;
        }
        return 0;
    }

    /** Берёт в руку вещь из инвентаря, прежнюю убирает обратно. */
    private void equip(ItemStack wanted) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (wanted.isEmpty() || inventory.getItem(i) != wanted) continue;
            ItemStack old = getMainHandItem();
            setItemSlot(EquipmentSlot.MAINHAND, inventory.removeItemNoUpdate(i));
            inventory.setItem(i, old);
            return;
        }
    }

    private List<ItemStack> tools() {
        List<ItemStack> list = new java.util.ArrayList<>();
        list.add(getMainHandItem());
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (isTool(inventory.getItem(i))) list.add(inventory.getItem(i));
        }
        return list;
    }

    private void equipFor(BlockState state) {
        ItemStack best = getMainHandItem();
        for (ItemStack tool : tools()) {
            if (score(tool, state) > score(best, state)) best = tool;
        }
        equip(best);
    }

    private float score(ItemStack tool, BlockState state) {
        boolean correct = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        return tool.getDestroySpeed(state) + (correct ? 1000 : 0);
    }

    private void equipWeapon() {
        ItemStack best = getMainHandItem();
        for (ItemStack tool : tools()) {
            if (damage(tool) > damage(best)) best = tool;
        }
        equip(best);
    }

    private static boolean giveable(ItemStack s) {
        return isTool(s) || nutrition(s) > 0 || isGolden(s) || s.is(Ids.itemTag("arrows"))
                || s.is(Ids.item("bow")) || s.is(Ids.item("crossbow")) || s.is(Ids.item("shield"))
                || s.is(Ids.item("totem_of_undying"));
    }

    private static boolean isTool(ItemStack stack) {
        return stack.is(Ids.itemTag("pickaxes")) || stack.is(Ids.itemTag("axes")) || stack.is(Ids.itemTag("swords"))
                || stack.is(Ids.itemTag("shovels")) || stack.is(Ids.itemTag("hoes"));
    }

    /** Меч лучше топора; чем прочнее, тем лучше. */
    private static float damage(ItemStack stack) {
        float quality = stack.getMaxDamage() / 100F;
        if (stack.is(Ids.itemTag("swords"))) return 100 + quality;
        if (stack.is(Ids.itemTag("axes"))) return 50 + quality;
        return 0;
    }

    private void wearTool() {
        getMainHandItem().hurtAndBreak(1, this, EquipmentSlot.MAINHAND);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (isDowned() && player.getItemInHand(hand).is(StickmenMod.REVIVER.get())) {
            if (!level().isClientSide()) {
                if (!player.getAbilities().instabuild) player.getItemInHand(hand).shrink(1);
                wakeUp();
            }
            return InteractionResult.SUCCESS;
        }
        if (!belongsTo(player)) return InteractionResult.PASS;
        // инструмент в руке игрока: отдать стикмену одним кликом
        ItemStack held = player.getItemInHand(hand);
        if (!isDowned() && !player.isShiftKeyDown() && giveable(held)) {
            if (!level().isClientSide()) {
                ItemStack rest = inventory.addItem(held.copy());
                player.setItemInHand(hand, rest);
                if (rest.isEmpty()) {
                    if (isTool(held)) equip(inventory.getItem(lastToolSlot()));
                    play(Gesture.NOD, 30);
                } else {
                    play(Gesture.NO, 30);
                }
            }
            return InteractionResult.SUCCESS;
        }
        if (!level().isClientSide()) {
            player.openMenu(new SimpleMenuProvider(
                    (id, playerInventory, p) -> ChestMenu.threeRows(id, playerInventory, inventory),
                    getDisplayName()));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void dropEquipment(ServerLevel level) {
        super.dropEquipment(level);
        ItemStack inHand = getMainHandItem();
        if (!inHand.isEmpty()) spawnAtLocation(level, inHand.copy());
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ItemStack inOff = getOffhandItem();
        if (!inOff.isEmpty()) spawnAtLocation(level, inOff.copy());
        setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.removeItemNoUpdate(i);
            if (!stack.isEmpty()) spawnAtLocation(level, stack);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (owner != null) output.store("StickOwner", UUIDUtil.CODEC, owner);
        output.putBoolean("Following", following);
        output.putInt("Variant", variant());
        output.putBoolean("Downed", isDowned());
        output.putInt("Food", food());
        output.putFloat("Saturation", saturation);
        output.putFloat("Exhaustion", exhaustion);
        output.putBoolean("NeedsFood", needsFood);
        ContainerHelper.saveAllItems(output.child("Pockets"), inventory.getItems());
        if (buildOrigin != null && paid) {
            output.putLong("BuildOrigin", buildOrigin.asLong());
            output.putInt("BuildDirection", buildDirection.get2DDataValue());
            output.putInt("BuildStep", buildStep);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        owner = input.read("StickOwner", UUIDUtil.CODEC).orElse(null);
        following = input.getBooleanOr("Following", true);
        entityData.set(VARIANT, input.getIntOr("Variant", 0));
        entityData.set(DOWNED, input.getBooleanOr("Downed", false));
        setFood(input.getIntOr("Food", 20));
        saturation = input.getFloatOr("Saturation", 5F);
        exhaustion = input.getFloatOr("Exhaustion", 0F);
        needsFood = input.getBooleanOr("NeedsFood", false);
        ContainerHelper.loadAllItems(input.childOrEmpty("Pockets"), inventory.getItems());
        input.getLong("BuildOrigin").ifPresent(pos -> {
            buildOrigin = BlockPos.of(pos);
            buildDirection = Direction.from2DDataValue(input.getIntOr("BuildDirection", 0));
            buildStep = input.getIntOr("BuildStep", 0);
            paid = true;
        });
    }

    private class WorkGoal extends Goal {
        private final Set<BlockPos> unreachable = new HashSet<>();
        private BlockPos block;
        private int digTicks;
        private int walkTicks;

        WorkGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (task == Task.NONE || eatTicks > 0) return false;
            if (task == Task.FIGHT) return true;
            return !needsFood; // голодный сначала ест или идёт к игроку
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            entityData.set(NEEDS, "");
            rangedMode = null;
            if (eatTicks == 0) stopUsing();
            reset();
            unreachable.clear();
            getNavigation().stop();
        }

        private void reset() {
            if (block != null) level().destroyBlockProgress(getId(), block, -1);
            block = null;
            digTicks = 0;
            walkTicks = 0;
        }

        private void finish(Gesture gesture) {
            task = Task.NONE;
            following = true;
            play(gesture, 60);
        }

        @Override
        public void tick() {
            taskTicks++;
            switch (task) {
                case GIVE -> give();
                case FIGHT -> fight();
                case COLLECT -> collect();
                case BUILD -> build();
                case NONE -> {}
                default -> dig();
            }
        }

        private void build() {
            Player player = owner == null ? null : level().getPlayerByUUID(owner);
            if (buildOrigin == null) {
                if (player == null) return;
                buildDirection = player.getDirection();
                BlockPos origin = player.blockPosition().relative(buildDirection, 4)
                        .relative(buildDirection.getClockWise(), -3);
                buildStep = 0;
                if (!siteIsFree(new House(origin, buildDirection))) {
                    player.sendSystemMessage(Component.literal(
                            stickName() + ": нужна пустая ровная площадка с травой 9 на 7"));
                    finish(Gesture.SHRUG);
                    return;
                }
                buildOrigin = origin;
            }

            if (!paid) {
                // ждём материалы рядом с игроком
                if (player != null && distanceToSqr(player) > 16) getNavigation().moveTo(player, 1.0);
                if (taskTicks % 20 != 0) return;
                String missing = missingMaterials();
                entityData.set(NEEDS, missing);
                if (!missing.isEmpty()) return;
                takeMaterials();
                paid = true;
            }

            entityData.set(NEEDS, "");
            House house = new House(buildOrigin, buildDirection);
            BlockPos spot = house.at(3, 0, -2);
            if (distanceToSqr(Vec3.atCenterOf(spot)) > 4) getNavigation().moveTo(spot.getX(), spot.getY(), spot.getZ(), 1.0);
            getLookControl().setLookAt(Vec3.atCenterOf(house.at(3, 4, 2)));
            if (taskTicks % 3 != 0) return;

            if (buildStep < house.steps.size()) {
                swingArm();
                for (House.Part part : house.steps.get(buildStep++)) {
                    BlockState old = level().getBlockState(part.pos());
                    boolean ground = part.pos().getY() < buildOrigin.getY() && old.is(Ids.blockTag("supports_vegetation"));
                    if (ground || old.canBeReplaced() || old.is(Ids.blockTag("flowers"))) {
                        // 18: не ломать половинки двери и кровати во время установки
                        level().setBlock(part.pos(), part.state(), part.state().is(Ids.block("water")) ? 3 : 18);
                    }
                }
                return;
            }

            // соединить заборы, стёкла и углы лестниц
            for (var step : house.steps) {
                for (House.Part part : step) {
                    BlockState now = level().getBlockState(part.pos());
                    if (now.is(part.state().getBlock()) && !now.is(Ids.block("water"))) {
                        level().setBlock(part.pos(),
                                Block.updateFromNeighbourShapes(now, level(), part.pos()), 2);
                    }
                }
            }
            buildOrigin = null;
            paid = false;
            finish(Gesture.CHEER);
        }

        private void give() {
            Player player = owner == null ? null : level().getPlayerByUUID(owner);
            if (player == null || taskTicks > 600) {
                finish(Gesture.SHRUG);
            } else if (distanceToSqr(player) > 9) {
                getNavigation().moveTo(player, 1.1);
            } else {
                for (int i = 0; i < inventory.getContainerSize(); i++) {
                    ItemStack stack = inventory.removeItemNoUpdate(i);
                    if (!stack.isEmpty()) {
                        level().addFreshEntity(new ItemEntity(level(),
                                player.getX(), player.getY() + 0.5, player.getZ(), stack));
                    }
                }
                ItemStack inHand = getMainHandItem();
                if (!inHand.isEmpty()) {
                    level().addFreshEntity(new ItemEntity(level(),
                            player.getX(), player.getY() + 0.5, player.getZ(), inHand.copy()));
                    setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                }
                finish(Gesture.BOW);
            }
        }

        private void fight() {
            if (taskTicks > 1200) {
                stopUsing();
                finish(Gesture.CHEER);
                return;
            }
            Monster enemy = nearestEnemy(14);
            if (enemy == null) { // караулим
                rangedMode = null;
                if (drawTicks > 0) stopUsing();
                return;
            }
            if (rangedMode == null) rangedMode = findRanged() != null && getRandom().nextFloat() < 0.6F;
            getLookControl().setLookAt(enemy, 30F, 30F);
            double distance = distanceTo(enemy);
            if (rangedMode) {
                ItemStack bow = findRanged();
                if (bow == null) { // кончились стрелы или лук сломан
                    rangedMode = false;
                    if (drawTicks > 0) stopUsing();
                    return;
                }
                if (distance < 5) { // слишком близко: отступаем, а если прижали, бьём
                    if (drawTicks > 0) stopUsing();
                    if (distance < 2.2) {
                        equipWeapon();
                        melee(enemy);
                    } else {
                        Vec3 away = position().subtract(enemy.position()).multiply(1, 0, 1);
                        if (away.lengthSqr() < 1.0E-4) away = new Vec3(1, 0, 0);
                        Vec3 target = position().add(away.normalize().scale(8));
                        getNavigation().moveTo(target.x, target.y, target.z, 1.3);
                    }
                    return;
                }
                if (distance > 18 || !hasLineOfSight(enemy)) {
                    if (drawTicks > 0) stopUsing();
                    getNavigation().moveTo(enemy, 1.1);
                    return;
                }
                getNavigation().stop();
                shoot(bow, enemy);
                return;
            }
            equipWeapon();
            getNavigation().moveTo(enemy, 1.2);
            melee(enemy);
        }

        private void melee(Monster enemy) {
            if (distanceToSqr(enemy) < 5 && taskTicks % 15 == 0) {
                swingArm();
                if (doHurtTarget((ServerLevel) level(), enemy)) {
                    wearTool();
                    exhaustion += 0.1F;
                }
            }
        }

        private void shoot(ItemStack bow, Monster enemy) {
            boolean crossbow = bow.is(Ids.item("crossbow"));
            if (shieldUp) { // щит и лук одновременно не держат
                stopUsing();
            }
            if (bow != getMainHandItem()) equip(bow);
            if (shotCooldown > 0) {
                shotCooldown--;
                return;
            }
            if (!isUsingItem()) {
                startUsingItem(InteractionHand.MAIN_HAND);
                drawTicks = 0;
            }
            if (++drawTicks < (crossbow ? 25 : 20)) return;
            ItemStack ammo = find(s -> s.is(Ids.itemTag("arrows")));
            if (ammo == null) {
                stopUsing();
                return;
            }
            var arrow = ProjectileUtil.getMobArrow(StickmanEntity.this, ammo.copyWithCount(1), 1.0F, bow);
            double dx = enemy.getX() - getX();
            double dy = enemy.getY(0.33) - arrow.getY();
            double dz = enemy.getZ() - getZ();
            arrow.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.2, dz, crossbow ? 3.15F : 1.6F, 6F);
            level().addFreshEntity(arrow);
            playSound(Ids.sound("entity.arrow.shoot"), 1F, 1F);
            ammo.shrink(1);
            if (getMainHandItem().is(bow.getItem())) wearTool();
            exhaustion += 0.05F;
            stopUsing();
            shotCooldown = crossbow ? 30 : 15;
        }

        private void collect() {
            var items = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(12, 4, 12),
                    i -> i.isAlive() && inventory.canAddItem(i.getItem()));
            if (items.isEmpty() || taskTicks > 600) {
                finish(Gesture.CHEER);
            } else {
                getNavigation().moveTo(items.get(0), 1.1);
            }
        }

        private boolean wanted(BlockPos pos) {
            BlockState state = level().getBlockState(pos);
            return switch (task) {
                case WOOD -> state.is(Ids.blockTag("logs")) && isTree(pos);
                case STONE -> state.is(Ids.block("stone")) || state.is(Ids.block("deepslate"));
                case COAL -> state.is(Ids.blockTag("coal_ores"));
                case IRON -> state.is(Ids.blockTag("iron_ores"));
                case COPPER -> state.is(Ids.blockTag("copper_ores"));
                case GOLD -> state.is(Ids.blockTag("gold_ores"));
                case DIAMOND -> state.is(Ids.blockTag("diamond_ores"));
                case REDSTONE -> state.is(Ids.blockTag("redstone_ores"));
                case LAPIS -> state.is(Ids.blockTag("lapis_ores"));
                case EMERALD -> state.is(Ids.blockTag("emerald_ores"));
                default -> false;
            };
        }

        /** Бревно без листвы рядом считаем постройкой и не трогаем. */
        private boolean isTree(BlockPos pos) {
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 7, 2))) {
                if (level().getBlockState(p).is(Ids.blockTag("leaves"))) return true;
            }
            return false;
        }

        /** Копаем только то, что открыто хотя бы с одной стороны. */
        private boolean exposed(BlockPos pos) {
            for (var side : net.minecraft.core.Direction.values()) {
                if (level().getBlockState(pos.relative(side)).isAir()) return true;
            }
            return false;
        }

        private BlockPos search() {
            BlockPos best = null;
            double bestDistance = Double.MAX_VALUE;
            BlockPos center = blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-12, -3, -12), center.offset(12, 6, 12))) {
                double distance = p.distSqr(center);
                // не копаем под собой
                if (distance < bestDistance && !p.equals(center.below()) && !unreachable.contains(p)
                        && wanted(p) && exposed(p)) {
                    best = p.immutable();
                    bestDistance = distance;
                }
            }
            return best;
        }

        /** Если подходящей кирки нет, показывает её в мыслях и ждёт. */
        private boolean waitingForPickaxe() {
            BlockState sample;
            int tier; // 0 деревянная, 1 каменная, 2 железная
            switch (task) {
                case STONE -> { sample = Ids.block("stone").defaultBlockState(); tier = 0; }
                case COAL -> { sample = Ids.block("coal_ore").defaultBlockState(); tier = 0; }
                case IRON -> { sample = Ids.block("iron_ore").defaultBlockState(); tier = 1; }
                case COPPER -> { sample = Ids.block("copper_ore").defaultBlockState(); tier = 1; }
                case LAPIS -> { sample = Ids.block("lapis_ore").defaultBlockState(); tier = 1; }
                case GOLD -> { sample = Ids.block("gold_ore").defaultBlockState(); tier = 2; }
                case DIAMOND -> { sample = Ids.block("diamond_ore").defaultBlockState(); tier = 2; }
                case REDSTONE -> { sample = Ids.block("redstone_ore").defaultBlockState(); tier = 2; }
                case EMERALD -> { sample = Ids.block("emerald_ore").defaultBlockState(); tier = 2; }
                default -> { return false; } // дереву кирка не нужна
            }
            if (tools().stream().anyMatch(t -> t.isCorrectToolForDrops(sample))) {
                entityData.set(NEEDS, "");
                return false;
            }
            reset();
            entityData.set(NEEDS, (100 + tier) + ":1;");
            Player player = owner == null ? null : level().getPlayerByUUID(owner);
            if (player != null && distanceToSqr(player) > 16) getNavigation().moveTo(player, 1.0);
            return true;
        }

        private void dig() {
            if (done >= limit) {
                finish(Gesture.CHEER);
                return;
            }
            if (waitingForPickaxe()) return;
            if (block == null || !wanted(block)) {
                reset();
                if (taskTicks % 10 != 0) return;
                block = search();
                if (block == null) {
                    finish(done > 0 ? Gesture.CHEER : Gesture.SHRUG);
                    return;
                }
            }
            getLookControl().setLookAt(block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5);
            if (getEyePosition().distanceToSqr(Vec3.atCenterOf(block)) > 20) {
                getNavigation().moveTo(block.getX() + 0.5, block.getY(), block.getZ() + 0.5, 1.0);
                if (++walkTicks > 120) {
                    unreachable.add(block);
                    reset();
                }
                return;
            }
            getNavigation().stop();
            BlockState state = level().getBlockState(block);
            equipFor(state);
            ItemStack tool = getMainHandItem();
            if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) {
                unreachable.add(block); // этот блок нашей киркой не взять
                reset();
                return;
            }
            float speed = tool.getDestroySpeed(state);
            if (speed > 1) speed += (float) getAttributeValue(Attributes.MINING_EFFICIENCY);
            int needed = Math.max(5, (int) Math.ceil(state.getDestroySpeed(level(), block) * 30 / speed));

            if (++digTicks % 8 == 0) swingArm();
            level().destroyBlockProgress(getId(), block, digTicks * 10 / needed);
            if (digTicks < needed) return;

            var drops = Block.getDrops(state, (ServerLevel) level(), block, null, StickmanEntity.this, tool);
            level().destroyBlock(block, false, StickmanEntity.this);
            boolean full = false;
            for (ItemStack drop : drops) {
                ItemStack rest = inventory.addItem(drop);
                if (!rest.isEmpty()) {
                    Block.popResource(level(), block, rest);
                    full = true;
                }
            }
            wearTool();
            exhaustion += 0.05F;
            done++;
            reset();
            if (full) finish(Gesture.SHRUG);
        }
    }

    /** Голодный без еды идёт к игроку и ждёт, пока его накормят. */
    private class HungerGoal extends Goal {
        private Player target;

        HungerGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!entityData.get(WANTS_FOOD) || owner == null) return false;
            target = level().getPlayerByUUID(owner);
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return entityData.get(WANTS_FOOD) && target != null && target.isAlive();
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(target, 30F, 30F);
            if (distanceToSqr(target) > 400 && target.onGround()) {
                teleportTo(target.getX(), target.getY(), target.getZ());
            } else if (distanceToSqr(target) > 6.25) {
                if (tickCount % 10 == 0) getNavigation().moveTo(target, 1.1);
            } else {
                getNavigation().stop();
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    private class FollowPlayerGoal extends Goal {
        private Player target;

        FollowPlayerGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!following || owner == null) return false;
            target = level().getPlayerByUUID(owner);
            return target != null && distanceToSqr(target) > 16;
        }

        @Override
        public boolean canContinueToUse() {
            return following && target.isAlive() && distanceToSqr(target) > 9;
        }

        @Override
        public void tick() {
            if (distanceToSqr(target) > 400 && target.onGround()) {
                teleportTo(target.getX(), target.getY(), target.getZ());
            } else if (tickCount % 10 == 0) {
                getNavigation().moveTo(target, 1.0);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }
}

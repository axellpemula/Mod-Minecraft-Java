/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/Modules.java
 */

package com.axell.voidclient.client.meteor.systems.modules;

import com.axell.voidclient.client.meteor.systems.modules.combat.AnchorAura;
import com.axell.voidclient.client.meteor.systems.modules.combat.AntiAnchor;
import com.axell.voidclient.client.meteor.systems.modules.combat.AntiAnvil;
import com.axell.voidclient.client.meteor.systems.modules.combat.AntiBed;
import com.axell.voidclient.client.meteor.systems.modules.combat.ArrowDodge;
import com.axell.voidclient.client.meteor.systems.modules.combat.AttributeSwap;
import com.axell.voidclient.client.meteor.systems.modules.combat.AutoAnvil;
import com.axell.voidclient.client.meteor.systems.modules.combat.AutoArmor;
import com.axell.voidclient.client.meteor.systems.modules.combat.AutoCity;
import com.axell.voidclient.client.meteor.systems.modules.combat.AutoEXP;
import com.axell.voidclient.client.meteor.systems.modules.combat.AutoLog;
import com.axell.voidclient.client.meteor.systems.modules.combat.AutoTrap;
import com.axell.voidclient.client.meteor.systems.modules.combat.AutoWeapon;
import com.axell.voidclient.client.meteor.systems.modules.combat.AutoWeb;
import com.axell.voidclient.client.meteor.systems.modules.combat.BedAura;
import com.axell.voidclient.client.meteor.systems.modules.combat.BowAimbot;
import com.axell.voidclient.client.meteor.systems.modules.combat.BowSpam;
import com.axell.voidclient.client.meteor.systems.modules.combat.Burrow;
import com.axell.voidclient.client.meteor.systems.modules.combat.CrystalAura;
import com.axell.voidclient.client.meteor.systems.modules.combat.Hitboxes;
import com.axell.voidclient.client.meteor.systems.modules.combat.HoleFiller;
import com.axell.voidclient.client.meteor.systems.modules.combat.KillAura;
import com.axell.voidclient.client.meteor.systems.modules.combat.Offhand;
import com.axell.voidclient.client.meteor.systems.modules.combat.Quiver;
import com.axell.voidclient.client.meteor.systems.modules.combat.SelfAnvil;
import com.axell.voidclient.client.meteor.systems.modules.combat.SelfTrap;
import com.axell.voidclient.client.meteor.systems.modules.combat.SelfWeb;
import com.axell.voidclient.client.meteor.systems.modules.combat.Surround;
import com.axell.voidclient.client.meteor.systems.modules.movement.AirJump;
import com.axell.voidclient.client.meteor.systems.modules.movement.Anchor;
import com.axell.voidclient.client.meteor.systems.modules.movement.AntiVoid;
import com.axell.voidclient.client.meteor.systems.modules.movement.AutoJump;
import com.axell.voidclient.client.meteor.systems.modules.movement.AutoWalk;
import com.axell.voidclient.client.meteor.systems.modules.movement.AutoWasp;
import com.axell.voidclient.client.meteor.systems.modules.movement.Blink;
import com.axell.voidclient.client.meteor.systems.modules.movement.ClickTP;
import com.axell.voidclient.client.meteor.systems.modules.movement.ElytraBoost;
import com.axell.voidclient.client.meteor.systems.modules.movement.elytrafly.ElytraFly;
import com.axell.voidclient.client.meteor.systems.modules.movement.EntityControl;
import com.axell.voidclient.client.meteor.systems.modules.movement.FastClimb;
import com.axell.voidclient.client.meteor.systems.modules.movement.Flight;
import com.axell.voidclient.client.meteor.systems.modules.movement.GUIMove;
import com.axell.voidclient.client.meteor.systems.modules.movement.HighJump;
import com.axell.voidclient.client.meteor.systems.modules.movement.Jesus;
import com.axell.voidclient.client.meteor.systems.modules.movement.LongJump;
import com.axell.voidclient.client.meteor.systems.modules.movement.NoFall;
import com.axell.voidclient.client.meteor.systems.modules.movement.NoSlow;
import com.axell.voidclient.client.meteor.systems.modules.movement.Parkour;
import com.axell.voidclient.client.meteor.systems.modules.movement.ReverseStep;
import com.axell.voidclient.client.meteor.systems.modules.movement.SafeWalk;
import com.axell.voidclient.client.meteor.systems.modules.movement.Scaffold;
import com.axell.voidclient.client.meteor.systems.modules.movement.Slippy;
import com.axell.voidclient.client.meteor.systems.modules.movement.Sneak;
import com.axell.voidclient.client.meteor.systems.modules.movement.speed.Speed;
import com.axell.voidclient.client.meteor.systems.modules.movement.Spider;
import com.axell.voidclient.client.meteor.systems.modules.movement.Sprint;
import com.axell.voidclient.client.meteor.systems.modules.movement.Step;
import com.axell.voidclient.client.meteor.systems.modules.movement.TridentBoost;
import com.axell.voidclient.client.meteor.systems.modules.movement.Velocity;
import com.axell.voidclient.client.meteor.systems.modules.misc.AntiPacketKick;
import com.axell.voidclient.client.meteor.systems.modules.misc.AutoReconnect;
import com.axell.voidclient.client.meteor.systems.modules.misc.BetterBeacons;
import com.axell.voidclient.client.meteor.systems.modules.misc.BetterChat;
import com.axell.voidclient.client.meteor.systems.modules.misc.Notebot;
import com.axell.voidclient.client.meteor.systems.modules.misc.swarm.Swarm;
import com.axell.voidclient.client.meteor.systems.modules.misc.BookBot;
import com.axell.voidclient.client.meteor.systems.modules.misc.InventoryTweaks;
import com.axell.voidclient.client.meteor.systems.modules.misc.MessageAura;
import com.axell.voidclient.client.meteor.systems.modules.misc.Notifier;
import com.axell.voidclient.client.meteor.systems.modules.misc.PacketCanceller;
import com.axell.voidclient.client.meteor.systems.modules.misc.PacketLogger;
import com.axell.voidclient.client.meteor.systems.modules.misc.ServerSpoof;
import com.axell.voidclient.client.meteor.systems.modules.misc.SoundBlocker;
import com.axell.voidclient.client.meteor.systems.modules.misc.Spam;
import com.axell.voidclient.client.meteor.pathing.BaritoneUtils;
import com.axell.voidclient.client.meteor.systems.modules.world.Excavator;
import com.axell.voidclient.client.meteor.systems.modules.world.Ambience;
import com.axell.voidclient.client.meteor.systems.modules.world.AutoBreed;
import com.axell.voidclient.client.meteor.systems.modules.world.AutoBrewer;
import com.axell.voidclient.client.meteor.systems.modules.world.AutoMount;
import com.axell.voidclient.client.meteor.systems.modules.world.AutoNametag;
import com.axell.voidclient.client.meteor.systems.modules.world.AutoShearer;
import com.axell.voidclient.client.meteor.systems.modules.world.AutoSign;
import com.axell.voidclient.client.meteor.systems.modules.world.AutoSmelter;
import com.axell.voidclient.client.meteor.systems.modules.world.BuildHeight;
import com.axell.voidclient.client.meteor.systems.modules.world.Collisions;
import com.axell.voidclient.client.meteor.systems.modules.world.EChestFarmer;
import com.axell.voidclient.client.meteor.systems.modules.world.EndermanLook;
import com.axell.voidclient.client.meteor.systems.modules.world.Flamethrower;
import com.axell.voidclient.client.meteor.systems.modules.world.HighwayBuilder;
import com.axell.voidclient.client.meteor.systems.modules.world.LiquidFiller;
import com.axell.voidclient.client.meteor.systems.modules.world.NoGhostBlocks;
import com.axell.voidclient.client.meteor.systems.modules.world.Nuker;
import com.axell.voidclient.client.meteor.systems.modules.world.PacketMine;
import com.axell.voidclient.client.meteor.systems.modules.world.SpawnProofer;
import com.axell.voidclient.client.meteor.systems.modules.world.StashFinder;
import com.axell.voidclient.client.meteor.systems.modules.world.Timer;
import com.axell.voidclient.client.meteor.systems.modules.player.AirPlace;
import com.axell.voidclient.client.meteor.systems.modules.player.AntiAFK;
import com.axell.voidclient.client.meteor.systems.modules.player.AntiHunger;
import com.axell.voidclient.client.meteor.systems.modules.player.AutoClicker;
import com.axell.voidclient.client.meteor.systems.modules.player.AutoEat;
import com.axell.voidclient.client.meteor.systems.modules.player.AutoFish;
import com.axell.voidclient.client.meteor.systems.modules.player.AutoGap;
import com.axell.voidclient.client.meteor.systems.modules.player.AutoMend;
import com.axell.voidclient.client.meteor.systems.modules.player.AutoReplenish;
import com.axell.voidclient.client.meteor.systems.modules.player.AutoRespawn;
import com.axell.voidclient.client.meteor.systems.modules.player.AutoTool;
import com.axell.voidclient.client.meteor.systems.modules.player.BreakDelay;
import com.axell.voidclient.client.meteor.systems.modules.player.ChestSwap;
import com.axell.voidclient.client.meteor.systems.modules.player.EXPThrower;
import com.axell.voidclient.client.meteor.systems.modules.player.FakePlayer;
import com.axell.voidclient.client.meteor.systems.modules.player.FastUse;
import com.axell.voidclient.client.meteor.systems.modules.player.GhostHand;
import com.axell.voidclient.client.meteor.systems.modules.player.InstantRebreak;
import com.axell.voidclient.client.meteor.systems.modules.player.LiquidInteract;
import com.axell.voidclient.client.meteor.systems.modules.player.MiddleClickExtra;
import com.axell.voidclient.client.meteor.systems.modules.player.Multitask;
import com.axell.voidclient.client.meteor.systems.modules.player.NameProtect;
import com.axell.voidclient.client.meteor.systems.modules.player.NoInteract;
import com.axell.voidclient.client.meteor.systems.modules.player.NoMiningTrace;
import com.axell.voidclient.client.meteor.systems.modules.player.NoRotate;
import com.axell.voidclient.client.meteor.systems.modules.player.NoStatusEffects;
import com.axell.voidclient.client.meteor.systems.modules.player.Portals;
import com.axell.voidclient.client.meteor.systems.modules.player.PotionSaver;
import com.axell.voidclient.client.meteor.systems.modules.player.Reach;
import com.axell.voidclient.client.meteor.systems.modules.player.Rotation;
import com.axell.voidclient.client.meteor.systems.modules.player.SpeedMine;
import com.axell.voidclient.client.meteor.systems.modules.render.*;
import com.axell.voidclient.client.meteor.systems.modules.render.blockesp.BlockESP;
import com.axell.voidclient.client.meteor.systems.modules.render.marker.Marker;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.game.GameJoinedEvent;
import com.axell.voidclient.client.meteor.events.game.GameLeftEvent;
import com.axell.voidclient.client.meteor.events.game.OpenScreenEvent;
import com.axell.voidclient.client.meteor.events.meteor.ActiveModulesChangedEvent;
import com.axell.voidclient.client.meteor.events.meteor.KeyInputEvent;
import com.axell.voidclient.client.meteor.events.meteor.ModuleBindChangedEvent;
import com.axell.voidclient.client.meteor.events.meteor.MouseClickEvent;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.settings.SettingGroup;
import com.axell.voidclient.client.meteor.systems.System;
import com.axell.voidclient.client.meteor.systems.Systems;
import com.axell.voidclient.client.meteor.utils.Utils;
import com.axell.voidclient.client.meteor.utils.misc.Keybind;
import com.axell.voidclient.client.meteor.utils.misc.input.Input;
import com.axell.voidclient.client.meteor.utils.misc.input.KeyAction;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.io.File;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class Modules extends System<Modules> {
    private static final List<Category> CATEGORIES = new ArrayList<>();

    private final Map<Class<? extends Module>, Module> moduleInstances = new Reference2ReferenceOpenHashMap<>();
    private final Map<Category, List<Module>> groups = new Reference2ReferenceOpenHashMap<>();

    private final Set<Module> active = new ReferenceOpenHashSet<>();
    private Module moduleToBind;
    private boolean awaitingKeyRelease = false;

    public Modules() {
        super("modules");
    }

    public static Modules get() {
        return Systems.get(Modules.class);
    }

    /** Every ported module is listed here (one line each), grouped by category like Meteor's Modules. */
    @Override
    public void init() {
        initCombat();
        initPlayer();
        initMovement();
        initWorld();
        initMisc();
        initRender();
    }

    // Meteor AutoTotem and Criticals are not ported: Void keeps Auto-Totem and Auto Critical
    private void initCombat() {
        add(new AnchorAura());
        add(new AntiAnchor());
        add(new AntiAnvil());
        add(new AntiBed());
        add(new ArrowDodge());
        add(new AttributeSwap());
        add(new AutoAnvil());
        add(new AutoArmor());
        add(new AutoCity());
        add(new AutoEXP());
        add(new AutoLog());
        add(new AutoTrap());
        add(new AutoWeapon());
        add(new AutoWeb());
        add(new BedAura());
        add(new BowAimbot());
        add(new BowSpam());
        add(new Burrow());
        add(new CrystalAura());
        add(new Hitboxes());
        add(new HoleFiller());
        add(new KillAura());
        add(new Offhand());
        add(new Quiver());
        add(new SelfAnvil());
        add(new SelfTrap());
        add(new SelfWeb());
        add(new Surround());
    }

    private void initMovement() {
        add(new AirJump());
        add(new Anchor());
        add(new AntiVoid());
        add(new AutoJump());
        add(new AutoWalk());
        add(new AutoWasp());
        add(new Blink());
        add(new ClickTP());
        add(new ElytraBoost());
        add(new ElytraFly());
        add(new EntityControl());
        add(new FastClimb());
        add(new Flight());
        add(new GUIMove());
        add(new HighJump());
        add(new Jesus());
        add(new LongJump());
        add(new NoFall());
        add(new NoSlow());
        add(new Parkour());
        add(new ReverseStep());
        add(new SafeWalk());
        add(new Scaffold());
        add(new Slippy());
        add(new Sneak());
        add(new Speed());
        add(new Spider());
        add(new Sprint());
        add(new Step());
        add(new TridentBoost());
        add(new Velocity());
    }

    // Meteor DiscordPresence is not ported
    private void initMisc() {
        add(new AntiPacketKick());
        add(new AutoReconnect());
        add(new BetterBeacons());
        add(new BetterChat());
        add(new BookBot());
        add(new InventoryTweaks());
        add(new MessageAura());
        add(new Notebot());
        add(new Notifier());
        add(new PacketCanceller());
        add(new PacketLogger());
        add(new ServerSpoof());
        add(new SoundBlocker());
        add(new Spam());
        add(new Swarm());
    }

    // Meteor VeinMiner and InfinityMiner are not ported (Void has its own); Excavator only exists with Baritone
    private void initWorld() {
        add(new Ambience());
        add(new AutoBreed());
        add(new AutoBrewer());
        add(new AutoMount());
        add(new AutoNametag());
        add(new AutoShearer());
        add(new AutoSign());
        add(new AutoSmelter());
        add(new BuildHeight());
        add(new Collisions());
        add(new EChestFarmer());
        add(new EndermanLook());
        if (BaritoneUtils.IS_AVAILABLE) add(new Excavator());
        add(new Flamethrower());
        add(new HighwayBuilder());
        add(new LiquidFiller());
        add(new NoGhostBlocks());
        add(new Nuker());
        add(new PacketMine());
        add(new SpawnProofer());
        add(new StashFinder());
        add(new Timer());
    }

    private void initPlayer() {
        add(new AirPlace());
        add(new AntiAFK());
        add(new AntiHunger());
        add(new AutoClicker());
        add(new AutoEat());
        add(new AutoFish());
        add(new AutoGap());
        add(new AutoMend());
        add(new AutoReplenish());
        add(new AutoRespawn());
        add(new AutoTool());
        add(new BreakDelay());
        add(new ChestSwap());
        add(new EXPThrower());
        add(new FakePlayer());
        add(new FastUse());
        add(new GhostHand());
        add(new InstantRebreak());
        add(new LiquidInteract());
        add(new MiddleClickExtra());
        add(new Multitask());
        add(new NameProtect());
        add(new NoInteract());
        add(new NoMiningTrace());
        add(new NoRotate());
        add(new NoStatusEffects());
        add(new Portals());
        add(new PotionSaver());
        add(new Reach());
        add(new Rotation());
        add(new SpeedMine());
    }

    private void initRender() {
        add(new BetterTab());
        add(new BetterTooltips());
        add(new BlockESP());
        add(new BlockSelection());
        add(new Blur());
        add(new BossStack());
        add(new Breadcrumbs());
        add(new BreakIndicators());
        add(new CameraTweaks());
        add(new Chams());
        add(new CityESP());
        add(new EntityOwner());
        add(new ESP());
        add(new Freecam());
        add(new FreeLook());
        add(new HandView());
        add(new HoleESP());
        add(new ItemHighlight());
        add(new ItemPhysics());
        add(new LightOverlay());
        add(new LogoutSpots());
        add(new Marker());
        add(new Nametags());
        add(new NoRender());
        add(new PopChams());
        add(new TimeChanger());
        add(new Tracers());
        add(new Trail());
        add(new Trajectories());
        add(new TunnelESP());
        add(new VoidESP());
        add(new WallHack());
        add(new WeatherChanger());
        add(new Xray());
        add(new Zoom());
    }

    @Override
    public void load(File folder) {
        for (Module module : getAll()) {
            for (SettingGroup group : module.settings) {
                for (Setting<?> setting : group) setting.reset();
            }
        }

        super.load(folder);
    }

    public void sortModules() {
        for (List<Module> modules : groups.values()) {
            modules.sort(Comparator.comparing(o -> o.title));
        }
    }

    public static void registerCategory(Category category) {
        if (!Categories.REGISTERING)
            throw new RuntimeException("Modules.registerCategory - Cannot register category outside of onRegisterCategories callback.");

        CATEGORIES.add(category);
    }

    public static Iterable<Category> loopCategories() {
        return CATEGORIES;
    }

    @SuppressWarnings("unchecked")
    public <T extends Module> T get(Class<T> klass) {
        return (T) moduleInstances.get(klass);
    }

    @SuppressWarnings("unused")
    public <T extends Module> Optional<T> getOptional(Class<T> klass) {
        return Optional.ofNullable(get(klass));
    }

    public Module get(String name) {
        for (Module module : moduleInstances.values()) {
            if (module.name.equalsIgnoreCase(name)) return module;
        }

        return null;
    }

    public boolean isActive(Class<? extends Module> klass) {
        Module module = get(klass);
        return module != null && module.isActive();
    }

    public List<Module> getGroup(Category category) {
        return groups.computeIfAbsent(category, unused -> new ArrayList<>());
    }

    public Collection<Module> getAll() {
        return moduleInstances.values();
    }


    public int getCount() {
        return moduleInstances.size();
    }

    public Collection<Module> getActive() {
        return active;
    }

    public List<Pair<Module, String>> searchTitles(String text) {
        Object2IntMap<Pair<Module, String>> modules = new Object2IntOpenHashMap<>();

        for (Module module : this.moduleInstances.values()) {
            String title = module.title;
            int score = Utils.searchLevenshteinDefault(title, text, false);

            {
                for (String alias : module.aliases) {
                    int aliasScore = Utils.searchLevenshteinDefault(alias, text, false);
                    if (aliasScore < score) {
                        title = module.title + " (" + alias + ")";
                        score = aliasScore;
                    }
                }
            }

            modules.put(Pair.of(module, title), score);
        }

        List<Pair<Module, String>> l = new ArrayList<>(modules.keySet());
        l.sort(Comparator.comparingInt(modules::getInt));

        return l;
    }

    public Set<Module> searchSettingTitles(String text) {
        Map<Module, Integer> modules = new HashMap<>();

        for (Module module : this.moduleInstances.values()) {
            int lowest = Integer.MAX_VALUE;
            for (SettingGroup sg : module.settings) {
                for (Setting<?> setting : sg) {
                    int score = Utils.searchLevenshteinDefault(setting.title, text, false);
                    if (score < lowest) lowest = score;
                }
            }
            modules.put(module, modules.getOrDefault(module, 0) + lowest);
        }

        // Meteor's ValueComparableMap: lowest score first
        Set<Module> sorted = new LinkedHashSet<>();
        modules.entrySet().stream().sorted(Map.Entry.comparingByValue()).forEach(e -> sorted.add(e.getKey()));
        return sorted;
    }

    void addActive(Module module) {
        synchronized (active) {
            if (active.add(module)) {
                VoidCore.EVENT_BUS.post(ActiveModulesChangedEvent.get());
            }
        }
    }

    void removeActive(Module module) {
        synchronized (active) {
            if (active.remove(module)) {
                VoidCore.EVENT_BUS.post(ActiveModulesChangedEvent.get());
            }
        }
    }

    // Binding

    public void setModuleToBind(Module moduleToBind) {
        this.moduleToBind = moduleToBind;
    }

    /***
     * Meteor: BindCommand (Void: dashboard keybind button)
     * For ensuring we don't instantly bind the module to the enter key.
     */
    public void awaitKeyRelease() {
        this.awaitingKeyRelease = true;
    }

    public boolean isBinding() {
        return moduleToBind != null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void onKeyBinding(KeyInputEvent event) {
        if (event.action == KeyAction.Release && onBinding(true, event.key(), event.modifiers())) event.cancel();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void onButtonBinding(MouseClickEvent event) {
        if (event.action == KeyAction.Release && onBinding(false, event.button(), 0)) event.cancel();
    }

    private boolean onBinding(boolean isKey, int value, int modifiers) {
        if (!isBinding()) return false;

        if (awaitingKeyRelease) {
            if (!isKey || (value != InputConstants.KEY_RETURN && value != InputConstants.KEY_NUMPADENTER)) return false;

            awaitingKeyRelease = false;
            return false;
        }

        if (moduleToBind.keybind.canBindTo(isKey, value, modifiers)) {
            moduleToBind.keybind.set(isKey, value, modifiers);
            moduleToBind.info("Bound to (highlight)%s(default).", moduleToBind.keybind);
        } else if (value == InputConstants.KEY_ESCAPE) {
            moduleToBind.keybind.set(Keybind.none());
            moduleToBind.info("Removed bind.");
        } else return false;

        VoidCore.EVENT_BUS.post(ModuleBindChangedEvent.get(moduleToBind));
        moduleToBind = null;

        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    private void onKey(KeyInputEvent event) {
        if (event.action == KeyAction.Repeat) return;
        onAction(true, event.key(), event.modifiers(), event.action == KeyAction.Press);
    }

    @EventHandler(priority = EventPriority.HIGH)
    private void onMouseClick(MouseClickEvent event) {
        if (event.action == KeyAction.Repeat) return;
        onAction(false, event.button(), 0, event.action == KeyAction.Press);
    }

    private void onAction(boolean isKey, int value, int modifiers, boolean isPress) {
        if (mc.screen != null || Input.isKeyPressed(InputConstants.KEY_F3)) return;

        // A bind with modifiers takes precedence over one without, so pressing Ctrl + G does not
        // also toggle a module bound to plain G.
        boolean modifierBindMatched = false;

        for (Module module : moduleInstances.values()) {
            if (module.keybind.hasMods() && module.keybind.matches(isKey, value, modifiers)) {
                modifierBindMatched = true;
                break;
            }
        }

        for (Module module : moduleInstances.values()) {
            if (modifierBindMatched && !module.keybind.hasMods()) continue;

            if (module.keybind.matches(isKey, value, modifiers) && (isPress || (module.toggleOnBindRelease && module.isActive()))) {
                module.toggle();
                module.sendToggledMsg();
            }
        }
    }

    // End of binding

    @EventHandler(priority = EventPriority.HIGHEST + 1)
    private void onOpenScreen(OpenScreenEvent event) {
        if (!Utils.canUpdate()) return;

        for (Module module : moduleInstances.values()) {
            if (module.toggleOnBindRelease && module.isActive()) {
                module.toggle();
                module.sendToggledMsg();
            }
        }
    }

    @EventHandler
    private void onGameJoined(GameJoinedEvent event) {
        synchronized (active) {
            for (Module module : getAll()) {
                if (module.isActive() && !module.runInMainMenu) {
                    VoidCore.EVENT_BUS.subscribe(module);
                    module.onActivate();
                }
            }
        }
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        synchronized (active) {
            for (Module module : getAll()) {
                if (module.isActive() && !module.runInMainMenu) {
                    VoidCore.EVENT_BUS.unsubscribe(module);
                    module.onDeactivate();
                }
            }
        }
    }

    public void disableAll() {
        synchronized (active) {
            for (Module module : getAll()) {
                module.disable();
            }
        }
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();

        ListTag modulesTag = new ListTag();
        for (Module module : getAll()) {
            CompoundTag moduleTag = module.toTag();
            if (moduleTag != null) modulesTag.add(moduleTag);
        }
        tag.put("modules", modulesTag);

        return tag;
    }

    @Override
    public Modules fromTag(CompoundTag tag) {
        disableAll();

        ListTag modulesTag = tag.getListOrEmpty("modules");
        for (Tag moduleTagI : modulesTag) {
            CompoundTag moduleTag = (CompoundTag) moduleTagI;
            Module module = get(moduleTag.getStringOr("name", ""));
            if (module != null) module.fromTag(moduleTag);
        }

        return this;
    }

    // INIT MODULES

    public void add(Module module) {
        // Check if the module's category is registered
        if (!CATEGORIES.contains(module.category)) {
            throw new RuntimeException("Modules.addModule - Module's category was not registered.");
        }

        // Remove the previous module with the same name
        AtomicReference<Module> removedModule = new AtomicReference<>();
        if (moduleInstances.values().removeIf(module1 -> {
            if (module1.name.equals(module.name)) {
                removedModule.set(module1);
                module1.settings.unregisterColorSettings();

                return true;
            }

            return false;
        })) {
            getGroup(removedModule.get().category).remove(removedModule.get());
        }

        // Add the module
        moduleInstances.put(module.getClass(), module);
        getGroup(module.category).add(module);

        // Register color settings for the module
        module.settings.registerColorSettings(module);
    }
}

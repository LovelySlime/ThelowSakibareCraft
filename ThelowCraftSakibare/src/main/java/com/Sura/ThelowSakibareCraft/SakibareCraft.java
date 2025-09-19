package com.Sura.ThelowSakibareCraft;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StringUtils;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@Mod(modid = SakibareCraft.MODID, version = SakibareCraft.VERSION, name = SakibareCraft.NAME, acceptedMinecraftVersions = "[1.8.9]")
public class SakibareCraft {
    public static final String MODID = "ThelowSakibareCraft";
    public static final String NAME = "ThelowSakibareCraft";
    public static final String VERSION = "1.0.0";

    // --- 設定項目 ---
    public static Configuration config;
    public static boolean enableObfuscate;
    public static int sakibareShareRate; // 占有率
    public static int sakibareTrustLevel; // 期待度
    public static List<String> itemNameHitList_Good;
    public static List<String> itemNameHitList_Bad;
    public static List<String> itemValueCheckTargets;
    private java.util.Map<String, Integer> inventorySnapshot = null;
    private int inventoryCheckDelay = 0;


    // --- 内部変数 ---
    private static final Random random = new Random();
    private static File customSakibareSound = null;
    private static final ResourceLocation defaultSakibareSound = new ResourceLocation(MODID, "sakibare");
    private static final Pattern CRAFT_MESSAGE_PATTERN = Pattern.compile("アイテム\\[(.*)\\]を作成しました");

    // インベントリチェック用
    private String itemToCheckInInventory = null;
    private EnumChatFormatting decidedColor;
    
 // public class SakibareCraft { の直下あたりに追記

 // 「1ティック前のインベントリ状態」をスロット単位で保存するMap
    private java.util.Map<Integer, ItemStackWrapper> lastKnownInventoryState = null;

    // 「最近チャットで確認されたNBT対象アイテム」と「有効期限(tick)」を保存するMap
    private java.util.Map<String, Integer> recentNbtChatMessages = new java.util.HashMap<>();

    // 「最近インベントリで増加が確認されたNBT対象アイテム」と「有効期限(tick)」を保存するMap
    private java.util.Map<String, Integer> recentNbtInventoryIncreases = new java.util.HashMap<>();

    @EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        File configFile = event.getSuggestedConfigurationFile();
        config = new Configuration(configFile);
        loadConfig();

        // カスタム音声ファイルの存在チェック
        File configDir = event.getModConfigurationDirectory();
        File modConfigDir = new File(configDir, MODID);
        if (!modConfigDir.exists()) {
            modConfigDir.mkdirs();
        }
        File soundFile = new File(modConfigDir, "sakibare.wav");
        if (soundFile.exists()) {
            customSakibareSound = soundFile;
            System.out.println("[" + NAME + "] Custom sound file found: " + customSakibareSound.getAbsolutePath());
        } else {
             System.out.println("[" + NAME + "] Custom sound file not found. Using default.");
        }
    }

    public static void loadConfig() {
        config.load();

        // --- General Settings ---
        config.addCustomCategoryComment("General", "Modの基本的な設定");
        enableObfuscate = config.getBoolean("EnableObfuscate", "General", true, "当たりアイテムの名前を難読化(obfuscate)するかどうか");
        sakibareShareRate = config.getInt("SakibareShareRate", "General", 75, 0, 100, "占有率(%): 当たりアイテムをクラフトした際、そのうち何%で先バレ音が鳴るか");
        sakibareTrustLevel = config.getInt("SakibareTrustLevel", "General", 75, 1, 100, "期待度(%): 先バレ音が鳴った際、それが当たりである確率。1未満は設定不可。");

        // --- Item Name Lists ---
        config.addCustomCategoryComment("ItemNameCheck", "アイテム名に特定の文字列が含まれているかで当たり外れを判定します");
        itemNameHitList_Good = Arrays.asList(config.getStringList("GoodHitItems", "ItemNameCheck", new String[]{"神弓", "DeathMask"}, "当たりと判定するアイテム名(部分一致)"));
        itemNameHitList_Bad = Arrays.asList(config.getStringList("BadHitItems", "ItemNameCheck", new String[]{"Halloween Mr.", "Halloween De", "ブリザードバ", "偽物のアイス"}, "ハズレと判定するアイテム名(部分一致)"));

        // --- Item Value Check ---
        config.addCustomCategoryComment("ItemValueCheck", 
            "アイテムの個体値(NBT)で当たりを判定します。\n" +
            "フォーマット: ItemName,CheckType,Threshold\n" +
            " - ItemName: 判定したいアイテム名(部分一致)\n" +
            " - CheckType: 判定に使うNBTタグの種類。'damage', 'slot', 'final_damage' を指定。\n" +
            "   - damage: NBTキー 'thelow_item_damage' (Double) を参照します。\n" +
            "   - slot: NBTキー 'thelow_item_max_slot' (Long) を参照します。\n" +
            "   - final_damage: 'damage' × 'slotに応じた倍率' で最終ダメージを計算します。\n" +
            " - Threshold: この値以上であれば当たりと判定します。");
        
        itemValueCheckTargets = Arrays.asList(config.getStringList("ValueCheckItems", "ItemValueCheck", 
            new String[]{
                "ポカリプスの杖,slot,5", 
                "ブリザードテンペ,final_damage,2500",
                "王宮騎士,final_damage,3000",
                "浮世の聖剣,final_damage,2550",
                "Impact,final_damage,2760",
                "Crash,fnal_damage,2760",
                "judgelight,final_damage,2700",
                "Codex of,damage,850",
                "ウィングアビス,final_damage,2600",
                "Rune of,final_damage,2400",
                "Halvan Je,final_damage,2610",
                "-Original-,final_damage,2800",
                "カタストロ,final_damage,3000"
            }, "判定対象のアイテムリスト"));
        
        if (config.hasChanged()) {
            config.save();
        }
    }

    public static void updateConfig(String category, String key, String value) {
        config.load();
        if(config.getCategory(category).containsKey(key)){
            config.getCategory(category).get(key).set(value);
        }
        config.save();
        loadConfig();
    }


    @EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
        ClientCommandHandler.instance.registerCommand(new SakibareConfigCommand());
    }
 // 既存のonChatReceivedメソッドをこちらに置き換え
    @SubscribeEvent
    public void onChatReceived(ClientChatReceivedEvent event) {
        String message = StringUtils.stripControlCodes(event.message.getUnformattedText());
        Matcher matcher = CRAFT_MESSAGE_PATTERN.matcher(message);

        if (matcher.matches()) {
            String craftedItemName = matcher.group(1);
            
            // --- チャット装飾処理は、NBTチェックとは無関係にこれまで通り即時実行 ---
            boolean isGoodHit = itemNameHitList_Good.stream().anyMatch(craftedItemName::contains);
            boolean isBadHit = itemNameHitList_Bad.stream().anyMatch(craftedItemName::contains);
            if (isGoodHit || isBadHit) {
                event.setCanceled(true);
                playSoundWithChance(isGoodHit);
                Minecraft.getMinecraft().thePlayer.addChatMessage(new ChatComponentText(createDecoratedMessage(craftedItemName, isGoodHit)));
            }

            // --- NBTチェック対象の場合、連携処理を行う ---
            if (itemValueCheckTargets.stream().anyMatch(rule -> craftedItemName.contains(rule.split(",")[0]))) {
                if (this.recentNbtInventoryIncreases.containsKey(craftedItemName)) {
                    // インベントリ増加が先に検知されていた場合
                    triggerNbtCheckByName(craftedItemName); // 新しいヘルパーを呼ぶ
                    this.recentNbtInventoryIncreases.remove(craftedItemName);
                } else {
                    // チャットが先だった場合
                    this.recentNbtChatMessages.put(craftedItemName, 20);
                }
            }
        }
    }

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getMinecraft().thePlayer == null) {
            return;
        }

        // --- 1. 初回スキャン or ログイン時の初期化 ---
        if (this.lastKnownInventoryState == null) {
            this.lastKnownInventoryState = new java.util.HashMap<>();
            for (int i = 0; i < Minecraft.getMinecraft().thePlayer.inventory.mainInventory.length; i++) {
                ItemStack stack = Minecraft.getMinecraft().thePlayer.inventory.mainInventory[i];
                if (stack != null) {
                    this.lastKnownInventoryState.put(i, new ItemStackWrapper(stack));
                }
            }
            return; // このティックでは比較しない
        }

        // --- 2. 現在のインベントリ状態をスロット単位でスキャン ---
        java.util.Map<Integer, ItemStackWrapper> currentInventoryState = new java.util.HashMap<>();
        for (int i = 0; i < Minecraft.getMinecraft().thePlayer.inventory.mainInventory.length; i++) {
            ItemStack stack = Minecraft.getMinecraft().thePlayer.inventory.mainInventory[i];
            if (stack != null) {
                currentInventoryState.put(i, new ItemStackWrapper(stack));
            }
        }

        // --- 3. 「前の状態」と比較し、「増えた」スロットとアイテムを特定 ---
        for (int i = 0; i < Minecraft.getMinecraft().thePlayer.inventory.mainInventory.length; i++) {
            ItemStackWrapper currentWrapper = currentInventoryState.get(i);
            ItemStackWrapper lastWrapper = this.lastKnownInventoryState.get(i);
            
            boolean isIncreased = false;
            // ケースA: 空のスロットに新しいアイテムが入った (0 -> 1)
            if (lastWrapper == null && currentWrapper != null) {
                isIncreased = true;
            }
            // ケースB: 既存のスタックにアイテムが追加された (1 -> 2)
            else if (lastWrapper != null && currentWrapper != null && currentWrapper.name.equals(lastWrapper.name) && currentWrapper.stackSize > lastWrapper.stackSize) {
                isIncreased = true;
            }

            if (isIncreased) {
                // NBTチェック対象のアイテムか確認
                if (itemValueCheckTargets.stream().anyMatch(rule -> currentWrapper.name.contains(rule.split(",")[0]))) {
                    if (this.recentNbtChatMessages.containsKey(currentWrapper.name)) {
                        // あった！ -> 連携成功。NBTチェックを実行
                        triggerNbtCheck(Minecraft.getMinecraft().thePlayer.inventory.mainInventory[i]);
                        this.recentNbtChatMessages.remove(currentWrapper.name);
                    } else {
                        // なかった -> こちらのフラグだけ立てて待機
                        this.recentNbtInventoryIncreases.put(currentWrapper.name, 20);
                    }
                }
            }
        }

        // --- 4. 状態の更新と、有効期限切れフラグの掃除 ---
        this.lastKnownInventoryState = currentInventoryState;
        this.recentNbtChatMessages.entrySet().removeIf(e -> e.setValue(e.getValue() - 1) <= 0);
        this.recentNbtInventoryIncreases.entrySet().removeIf(e -> e.setValue(e.getValue() - 1) <= 0);
    }
    
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (event.gui instanceof GuiChest) {
            GuiChest chestGui = (GuiChest) event.gui;
            IInventory chestInventory = ((ContainerChest)chestGui.inventorySlots).getLowerChestInventory();

            for (int i = 0; i < chestInventory.getSizeInventory(); i++) {
                ItemStack itemStack = chestInventory.getStackInSlot(i);
                if (itemStack != null) {
                    String itemName = StringUtils.stripControlCodes(itemStack.getDisplayName());
                    if (itemNameHitList_Good.stream().anyMatch(itemName::contains)) {
                        playSoundWithChance(true);
                        return;
                    }
                }
            }
        }
    }
    
    private void checkItemValue(ItemStack itemStack) {
    	System.err.println("Item Checkingt...");
        if (!itemStack.hasTagCompound()) return;

        NBTTagCompound nbt = itemStack.getTagCompound();
        String itemName = itemStack.getDisplayName();

        for (String rule : itemValueCheckTargets) {
            String[] parts = rule.split(",");
            if (parts.length != 3) continue;

            String targetName = parts[0];
            String checkType = parts[1].toLowerCase().trim();
            double threshold;
            try {
                threshold = Double.parseDouble(parts[2]);
            } catch (NumberFormatException e) {
                System.err.println("[" + NAME + "] Invalid threshold in config: " + parts[2]);
                continue;
            }

            if (itemName.contains(targetName)) {
                boolean isHit = false;
                double foundValue = 0;
                String unit = "";

                if (checkType.equals("damage")) {
                    if (nbt.hasKey("thelow_item_damage", 6)) { 
                        foundValue = nbt.getDouble("thelow_item_damage");
                        if (foundValue >= threshold) isHit = true;
                        unit = "ダメージ";
                    }
                } else if (checkType.equals("slot")) {
                    if (nbt.hasKey("thelow_item_max_slot", 4)) {
                        foundValue = nbt.getLong("thelow_item_max_slot");
                        if (foundValue >= threshold) isHit = true;
                        unit = "スロット";
                    }
                } else if (checkType.equals("final_damage")) {
                    if (nbt.hasKey("thelow_item_damage", 6) && nbt.hasKey("thelow_item_max_slot", 4)) {
                        double damage = nbt.getDouble("thelow_item_damage");
                        long maxSlot = nbt.getLong("thelow_item_max_slot");
                        
                        double multiplier;
                        if (maxSlot >= 5) multiplier = 3.255;
                        else if (maxSlot == 4) multiplier = 2.959;
                        else if (maxSlot == 3) multiplier = 2.573;
                        else if (maxSlot == 2) multiplier = 2.092;
                        else if (maxSlot == 1) multiplier = 1.550;
                        else multiplier = 1.0;

                        foundValue = damage * multiplier;
                        if (foundValue >= threshold) isHit = true;
                        unit = "最終ダメージ";
                    }
                }

                if (isHit) {
                    String valueString = checkType.equals("slot") ? String.format("%.0f", foundValue) : String.format("%.2f", foundValue);
                    IChatComponent hitMessage = new ChatComponentText("§6§l[激熱] §r" + itemName + " §rの個体値が閾値を超えました！ (" + unit + ": " + valueString + ")");
                    // Minecraft.getMinecraft().thePlayer.addChatMessage(hitMessage);
                    if (random.nextInt(1000) > 100) {
                    	System.err.println("[" + NAME + "] 当たり個体 [" + unit + "] - "+ foundValue + "/" + threshold + " > サウンドあり ");
                        playSound(true);
                        return;
                    }
                    System.err.println("[" + NAME + "] 当たり個体 [" + unit + "] - "+ foundValue + "/" + threshold + " > サウンドなし ");
                    return;
                }else if (random.nextInt(1000) < 50) {
                	playSound(true);
                	System.err.println("[" + NAME + "] はずれ個体 [" + unit + "] - "+ foundValue + "/" + threshold + " > サウンドあり ");
                	return;
                }
                System.err.println("[" + NAME + "] はずれ個体 [" + unit + "] - "+ foundValue + "/" + threshold + " > サウンドなし ");
                return;
            }
        }
    }

    private String createDecoratedMessage(String itemName, boolean isGoodHit) {
        EnumChatFormatting decidedColor;
        
        // 0-999の乱数を生成 (確率を細かく表現するため)
        int r = random.nextInt(1000);

        if (isGoodHit) {
            // 【当たり時】指定された占有率に基づいて色を決定
            if (r < 200) {         // 20%
                decidedColor = EnumChatFormatting.GRAY;
            } else if (r < 850) {  // 40%
                decidedColor = EnumChatFormatting.RED;
            } else {               // 15%
                decidedColor = EnumChatFormatting.GOLD;
            }
        } else {
            // 【ハズレ時】信頼度と占有率を両立させるための確率でガセ演出を決定
            if (r < 850) {         // 約28.3%
                decidedColor = EnumChatFormatting.GRAY;
            } else {               // 約13.4% (残りの 1000-866 = 134)
                decidedColor = EnumChatFormatting.RED;
            }
            // ※信頼度100%のGOLDはハズレ時には出現しない
        }

        String color = decidedColor + "" + EnumChatFormatting.BOLD;

        if (enableObfuscate) {
            // 色付き演出(灰色以外)の時だけ難読化
            return EnumChatFormatting.GREEN + "アイテム [" + color + EnumChatFormatting.OBFUSCATED + "?????" + EnumChatFormatting.GREEN + "] を作成しました";
        } else {
            // 通常のアイテム名表示
            return EnumChatFormatting.GREEN + "アイテム [" + color + itemName + EnumChatFormatting.GREEN + "] を作成しました";
        }
    }
    
    private void triggerNbtCheck(ItemStack itemStack) {
        System.err.println("[Sakibare] Handshake successful! Checking NBT for: " + itemStack.getDisplayName());
        checkItemValue(itemStack);
    }

    private void triggerNbtCheckByName(String itemName) {
        // 増加が先の場合、インベントリをスキャンして最新のアイテムを見つける必要がある
        // (スタック可能なアイテムの場合、一番最後のスロットにあるものを新しいと仮定する)
        ItemStack targetStack = null;
        for (ItemStack stack : Minecraft.getMinecraft().thePlayer.inventory.mainInventory) {
            if (stack != null && StringUtils.stripControlCodes(stack.getDisplayName()).equals(itemName)) {
                targetStack = stack; // 見つけたら更新し続ける
            }
        }
        if (targetStack != null) {
            triggerNbtCheck(targetStack);
        }
    }

    private void playSoundWithChance(boolean isHit) {
        double chance;
        if (isHit) {
            // 当たりの場合は、config設定の占有率で音が鳴る
            chance = sakibareShareRate;
        } else {
            // ハズレの場合は、config設定の期待度を使ってガセ音の確率を計算
            if (sakibareTrustLevel > 0 && sakibareTrustLevel < 100) {
                chance = (double)sakibareShareRate / sakibareTrustLevel * (100.0 - sakibareTrustLevel);
            } else {
                chance = 0;
            }
        }

        if (random.nextDouble() * 100.0 < chance) {
            playSound(false);
        }
    }

    /**
     * 音声ファイルを再生する
     * @param force 再生確率を無視して必ず再生するか
     */
    public static void playSound(boolean force) { // コマンドからアクセス出来るようにpublic staticに変更
         if (!force) {
             // playSoundWithChance is now responsible for chance calculation
         }

        if (customSakibareSound != null) {
            Minecraft.getMinecraft().thePlayer.playSound(MODID.toLowerCase() + ":sakibare", 1.0F, 1.0F);
        } else {
            PositionedSoundRecord sound = PositionedSoundRecord.create(defaultSakibareSound, 1.0F);
            Minecraft.getMinecraft().getSoundHandler().playSound(sound);
        }
    }
    
 // SakibareCraftクラスの一番下、閉じ括弧 } の直前などに追加
    private static class ItemStackWrapper {
        final String name;
        final int stackSize;

        ItemStackWrapper(ItemStack stack) {
            this.name = StringUtils.stripControlCodes(stack.getDisplayName());
            this.stackSize = stack.stackSize;
        }
    }
    
    
}


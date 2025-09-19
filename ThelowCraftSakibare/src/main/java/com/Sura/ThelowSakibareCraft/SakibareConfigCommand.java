package com.Sura.ThelowSakibareCraft;

import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

public class SakibareConfigCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "sakibarecfg";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/sakibarecfg <setting> <value>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0; // 誰でも使えるように
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 1) {
            throw new WrongUsageException(getCommandUsage(sender));
        }

        String setting = args[0].toLowerCase();
        
        // 値の表示
        if (args.length == 1) {
            if (setting.equals("obfuscate")) {
                sender.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + "[Sakibare]" + EnumChatFormatting.YELLOW + "現在の難読化設定: " + SakibareCraft.enableObfuscate));
            } else if (setting.equals("senyuu")) {
                sender.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + "[Sakibare]" + EnumChatFormatting.YELLOW + "現在の占有率: " + SakibareCraft.sakibareShareRate + "%"));
            } else if (setting.equals("sinraido")) {
                sender.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + "[Sakibare]" + EnumChatFormatting.YELLOW + "現在の期待度: " + SakibareCraft.sakibareTrustLevel + "%"));
            } else {
                 sender.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + "[Sakibare]" + EnumChatFormatting.YELLOW + EnumChatFormatting.RED + "不明な設定項目です。"));
            }
            return;
        }

        // 値の設定
        if (args.length == 2) {
            String value = args[1];
            try {
                 switch (setting) {
                    case "obfuscate":
                        boolean boolVal = parseBoolean(value);
                        SakibareCraft.updateConfig("general", "EnableObfuscate", value);
                        sender.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + "[Sakibare] " + EnumChatFormatting.YELLOW + "難読化設定を " + boolVal + " に変更しました。"));
                        break;

                    case "senyuu":
                        int shareRate = parseInt(value, 0, 100);
                        SakibareCraft.updateConfig("general", "SakibareShareRate", value);
                        sender.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + "[Sakibare] " + EnumChatFormatting.YELLOW + "占有率を " + shareRate + "% に変更しました。"));
                        break;
                    
                    case "sinraido":
                        int trustLevel = parseInt(value, 1, 100);
                        SakibareCraft.updateConfig("general", "SakibareTrustLevel", value);
                        sender.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + "[Sakibare] " + EnumChatFormatting.YELLOW + "期待度を " + trustLevel + "% に変更しました。"));
                        break;

                    default:
                         throw new CommandException("不明な設定項目です: " + setting);
                }
            } catch (NumberFormatException e) {
                throw new CommandException(value + " は有効な数値ではありません。");
            }
        } else {
            throw new WrongUsageException(getCommandUsage(sender));
        }
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos pos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "obfuscate", "senyuu", "sinraido");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("obfuscate")) {
            return getListOfStringsMatchingLastWord(args, "true", "false");
        }
        return null;
    }
}

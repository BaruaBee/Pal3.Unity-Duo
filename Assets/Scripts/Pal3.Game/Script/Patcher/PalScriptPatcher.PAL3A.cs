// ------------------------------------------------------------------------
//  Copyright (c) 2021-2026, Jiaqi (0x7c13) Liu. All rights reserved.
//  See LICENSE file in the project root for license information.
// ------------------------------------------------------------------------

#if PAL3A

namespace Pal3.Game.Script.Patcher
{
    using System.Collections.Generic;
    using Constants;
    using Core.Command;
    using Core.Command.SceCommands;

    public sealed class PalScriptPatcher : IPalScriptPatcher
    {
        public Dictionary<string, ICommand> PatchedCommands => new ()
        {
            {
                $"{936}_{PalScriptType.Scene}_{4036}_ 蜀中第一丐_{0}_{typeof(DialogueRenderTextCommand)}",
                new DialogueRenderTextCommand($"知道吗？您现在玩的{GameConstants.AppNameCNFull}是由\\i柒才\\r使用C#/Unity开发(完全重写)的复刻版，" +
                                              "免费开源且支持全平台(Win/Mac/Linux/iOS/Android)。" +
                                              "如果您是花钱得到的，那么恭喜您成为盗版游戏的受害者。" +
                                              "当前仍在进行完整流程和多平台验收，欢迎反馈遇到的问题。" +
                                              "另外，全平台都支持手柄哦~")
            },
            {
                $"{950}_{PalScriptType.Scene}_{4036}_ 蜀中第一丐_{0}_{typeof(DialogueRenderTextCommand)}",
                new DialogueRenderTextCommand($"知道嗎？您現在玩的{GameConstants.AppNameCNFull}是由\\i柒才\\r使用C#/Unity開發（完全重寫）的復刻版，" +
                                              "免費開源且支持全平台(Win/Mac/Linux/iOS/Android)。" +
                                              "如果您是花錢得到的，那麼恭喜您成為盜版遊戲的受害者。" +
                                              "目前仍在進行完整流程和多平台驗收，歡迎回饋遇到的問題。" +
                                              "另外，全平台都支持摇杆哦~")
            },
            {
                $"{936}_{PalScriptType.Scene}_{2002}_王蓬絮_{3648}_{typeof(PlaySfxCommand)}",
                new PlaySfxCommand("wd347", 1)
            },
            {
                $"{950}_{PalScriptType.Scene}_{2002}_王蓬絮_{3648}_{typeof(PlaySfxCommand)}",
                new PlaySfxCommand("wd347", 1)
            }
        };
    }
}

#endif
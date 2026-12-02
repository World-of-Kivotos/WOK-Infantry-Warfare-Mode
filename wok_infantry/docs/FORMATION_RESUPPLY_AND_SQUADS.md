# 编制补给点数与小队兵种

适用核心版本为 `0.7.0-beta.1`。以下命令需要管理员权限。阵营、编制、呼号、兵种、配装槽和装备条目支持 Tab 补全。装备使用配装目录条目 ID，例如 `m9a4`。含斜杠的条目名请用双引号，例如 `"custom/sidearm"`。

## 设置编制额度与单价

```mcfunction
/loadout supply academy default budget 1200
/loadout supply academy default budget
/loadout supply academy default price assault secondary m9a4 ammo 2
/loadout supply academy default price assault gadget_two portable_ammo_crate quantity 80
```

第一条给学院军的 `default` 编制设定本局 1200 点共享额度。第二条查询实际余额。第三条将该手枪的每发备用弹药定为 2 点。第四条将该配装条目的每件补给定为 80 点。单价范围为 1 到 10000，使用 -1 可恢复继承。额度 0 会停止消耗点数的重补给，-1 表示取消编制额度限制。各阵营、编制分别记账。调高或调低额度时保留本局已花点数，服务器重启保留支出，新一局重新开始计数。

- 小、中、大补给设施按实际发放件数或发数，同时消耗设施库存点数和已设置的编制额度。设施不够或编制额度不够时只发可负担的整数数量。载具弹药按完整包装发放。
- 玩家点选步兵栏中的装备按键，数量补给只补当前兵种合法配装槽中的缺额，可补空槽或剩余叠数。槽中存在运输物资、其他发放批次或其他装备时会保留原物。已有满额、点击重试、背包放不下的部分均不扣费。
- 设置编制额度后，尚未指定数量单价的装备默认每件 1 点。未设编制额度的旧编制沿用原补给设施行为，管理员仍可逐条开启数量补给。枪弹优先采用编制内的装备单价，其次采用世界 `wok_infantry-server.toml` 的 `[ammoSupply].pointCosts`，最后采用原弹种分类单价。全局设置示例为 `pointCosts = ["pack:556x45=2"]`。
- 首次部署仍按原规则发放初始配装和备用弹。己方基地连续补给完成时，先恢复配装叠数，再恢复备用弹，按实际增量消耗已设置的编制额度。基地不消耗野外设施库存。配装和名额策略随管理员导出的目录传递，战局余额只保存在世界内。

## 指定每个小队可以使用的兵种

```mcfunction
/loadout squad academy default alpha allow engineer=2
/loadout squad academy default bravo allow assault=6,support=2
/loadout squad academy default bravo
/loadout squad academy default alpha inherit
```

`allow` 替换指定呼号的兵种名单。上例中 Alpha 只开放两个工程兵席位，Bravo 最多六名突击兵和两名支援兵。省略 `=名额` 时沿用编制兵种上限。启用名单后，小队的实际可加入人数取名单名额总和与原容量的较小值。例如八人呼号可以只开放两个车组席位。至少保留一个席位，单项名额不得超过原容量。查询命令列出各兵种上限，0 表示该小队不可使用。最后一条恢复该呼号继承编制通用兵种规则。已有目录保持原有小队人数设置。规则修改立即保存并重新核对小队成员，加入、切换兵种及部署均按本队名单执行。

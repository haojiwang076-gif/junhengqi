# 汐听社区字幕部署

作品详情中的「社区字幕」按作品编号和音轨归集译本。用户可以上传 UTF-8 编码的 LRC、SRT 或 VTT 文件，每份最多 512 KiB。选用后，播放器将字幕保存在本机，同一音轨下次播放也能读取。字幕正文直接存在 Supabase 的 PostgreSQL 中，无需配置文件桶。

## 连接自己的 Supabase 项目

1. 在自己的 Supabase 项目中打开 Authentication 的 Sign In / Providers 设置，启用 Anonymous Sign-Ins。应用在首次打开社区字幕时创建匿名身份；清除应用数据后会获得新身份。上线前在 Authentication 的 Rate Limits 中检查匿名注册限额。
2. 在 SQL Editor 中以项目所有者身份运行同目录的 `schema.sql`。此脚本用于首次安装，会在事务中创建私有表及五个供客户端调用的函数。保持 `tidelilt` 为私有 schema，仅通过默认的 `public` 暴露 RPC。
3. 从项目设置复制 Project URL 和以 `sb_publishable_` 开头的 Publishable Key。客户端只接受可公开分发的 key。管理员密钥应留在服务端。
4. 在本地环境或 Gradle 用户配置中设置 `COMMUNITY_URL` 和 `COMMUNITY_KEY`，执行 `bash gradlew :app:assembleRelease`。两个值都留空时，作品页隐藏入口。要通过现有 GitHub APK 工作流构建，在仓库 Settings → Secrets and variables → Actions → Variables 设置同名变量，然后按既有流程发布。

## 审核与下架

上传后进入待审核列表。同一匿名身份更新同一作品、音轨和语言的译本会重新进入审核；重复提交完全相同的内容保留原状态。每个身份最多可同时有 12 份待审稿。可在项目 SQL Editor 中查看正文并核对作品、音轨及译者署名：

```sql
select id, created, work, track, language, credit, ext, body
from tidelilt.subtitles where not approved order by created;
```

审核通过时把查询结果中的 ID 和完整时间戳代入如下语句。更新零行代表稿件可能已被修改，请重新核对。

```sql
update tidelilt.subtitles set approved = true
where id = '<稿件UUID>' and created = '<审核时的时间戳>' and not approved;
```

如需下架，可用相同的 ID 和时间戳条件把 approved 设为 false。下架后不再出现在社区列表，之前下载到设备上的副本仍然可用。

## 排序与验收

「最多使用」按近 30 天选用过该译本的独立身份数排序。「好评优先」使用平滑后的点赞比例（点赞人数 + 1）/（历史使用人数 + 5），避免单个赞直接压过已有较多用户的译本。同一身份重复选用只更新时间，选用后可点赞或取消点赞，每条音轨每次最多显示 100 个译本。

在有两个测试身份的独立测试项目执行 `smoke.sql` 可检查访问权限、审核可见性、作品隔离、重复使用和点赞计数。测试会回滚。真机联调时，用第一台设备选中一条音轨并上传一份带时间轴的字幕，后台审核后在第二台设备刷新并选用；播放该音轨核对字幕时间，断网重播验证本地副本，再联网检查两种排序及点赞。

<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { BookOpen, Check, Info, LifeBuoy } from 'lucide-vue-next'
import LocaleToggle from '@/components/layout/LocaleToggle.vue'

// Concise in-plugin help page. The IX host toolbar already owns the single
// "back" affordance, so this page intentionally has no back/workspace button
// of its own.
const { locale } = useI18n()
const isEnglish = computed(() => locale.value === 'en-US')

const steps = computed(() => (
  isEnglish.value
    ? [
        {
          title: 'Point the plugin at your server',
          body: 'On first launch fill in the server address and mobile access token. Later you can change them in Settings → Server settings. The workspace is created per device — no BYOK account needed.',
        },
        {
          title: 'Use the default account or import your own',
          body: 'A default Xianyu account is ready in Accounts. To use another account, open Accounts → Add account and paste the Cookie JSON copied from the Xianyu web page; the default account can be updated at any time.',
        },
        {
          title: 'Create a monitoring task',
          body: 'Tasks → New task: keywords, price range, region, sort order and how many items to keep. Tasks can run once or on a schedule.',
        },
        {
          title: 'Read the results',
          body: 'Results are grouped by task. Each row shows the listing, the price history and the AI verdict. Tap an item to open it directly in the Xianyu app.',
        },
        {
          title: 'Wire up notifications',
          body: 'Settings → Notifications: ntfy, Bark, PushPlus, Gotify, WeCom, Telegram or a plain webhook. Delivery happens on the server.',
        },
      ]
    : [
        { title: '先连上你的服务端', body: '已内置团队服务器时首次进入会直接连上；需要更换服务器时在「系统设置 → 服务器设置」里改地址和接入令牌。工作区按设备自动创建，不需要 BYOK 账号密码。' },
        { title: '用默认账号，或导入自己的账号', body: '账号管理里已预置一个默认闲鱼账号，可直接建任务；想用自己的账号就点「添加账号」，粘贴从闲鱼网页复制的 Cookie JSON。默认账号也可以随时更新登录态。' },
        { title: '建一个监控任务', body: '任务 → 新建任务：关键词、价格区间、区域、排序方式、保留条数。可以只跑一次，也可以按计划反复跑。' },
        { title: '看采集结果', body: '结果按任务分组，每行是一条商品：价格走势、卖家情况，以及 AI 给出的推荐结论和理由。点商品会直接跳到手机上的闲鱼 App 查看。' },
        { title: '配好通知', body: '设置 → 通知：ntfy、Bark、PushPlus、Gotify、企业微信、Telegram 或自定义 webhook。推送由服务端发出。' },
      ]
))

const faqs = computed(() => (
  isEnglish.value
    ? [
        {
          question: 'The page shows a network error. What now?',
          answer: 'Either the server address is wrong, or the server is not reachable from this phone. Check that the exact URL opens in the phone browser first, then re-enter it in Settings → Server settings.',
        },
        {
          question: 'Do I need to log in?',
          answer: 'No. The plugin skips the BYOK account entirely: the server creates a private workspace keyed by this device. Monitoring still uses the Xianyu account you select in Accounts.',
        },
        {
          question: 'Where does the AI key go?',
          answer: 'The analysis runs inside the Python backend together with the crawler. The plugin syncs the model configured in IX (base URL, key and model) to your server workspace each time you open it, so you only configure the model once in IX. If IX has no model configured, you can still enter a separate server-side key in Server settings.',
        },
        {
          question: 'How long does a Xianyu Cookie last?',
          answer: 'Usually days to weeks. When it expires the task log reports a login failure; update the account with a fresh Cookie and restart the task.',
        },
        {
          question: 'Why is collection slow or empty?',
          answer: 'The crawler uses a real browser on the server. A slider CAPTCHA or a rate limit will interrupt a run — the log tells you which. Keeping one task at a time and spacing out schedules helps.',
        },
        {
          question: 'Where is my data stored?',
          answer: 'On the server, inside your own workspace. The phone only holds the UI, your server address/token and an encrypted copy of the AI key used to re-sync it.',
        },
      ]
    : [
        {
          question: '打开提示网络连接失败？',
          answer: '要么地址写错了，要么手机根本连不到那台服务器。先用手机浏览器把完整地址打开一次，能开再去「系统设置 → 服务器设置」里改。',
        },
        {
          question: '需要登录账号吗？',
          answer: '不需要。插件跳过了 BYOK 账号体系，服务端按本机设备号自动开一个独立工作区。采集用的是「账号管理」里选中的闲鱼账号。',
        },
        {
          question: 'AI Key 该填在哪里？',
          answer: 'AI 分析在后端 Python 进程里跟爬虫一起跑。插件每次进入时会把 IX「大模型设置」里的 Base URL、Key 和模型自动同步到你的服务器工作区，所以在 IX 里配一次就够了。IX 里还没配模型时，也可以在「服务器设置」里单独填一把给服务器用的 Key。',
        },
        { question: '闲鱼 Cookie 能用多久？', answer: '一般几天到几周。失效后任务日志会报登录失败，在账号管理里更新一份新的 Cookie，再把任务重跑即可。' },
        {
          question: '为什么采集很慢或者一条都没有？',
          answer: '爬虫在服务器上用真实浏览器跑。滑块验证、频率限制都会打断一次采集，具体原因看任务日志。同一时间只跑一个任务、把计划间隔拉开，成功率会高很多。',
        },
        {
          question: '数据存在哪里？',
          answer: '存在服务器上你自己的工作区里。手机上只有界面、服务器地址/令牌，以及一份加密的 AI Key 副本（用来每次进入时重新同步给服务端）。',
        },
      ]
))

const title = computed(() => (isEnglish.value ? 'How to use this plugin' : '插件使用说明'))
const stepsTitle = computed(() => (isEnglish.value ? 'Five steps' : '五步用起来'))
const faqTitle = computed(() => (isEnglish.value ? 'FAQ' : '常见问题'))
const ixNoteTitle = computed(() => (isEnglish.value ? 'Note on the IX form' : '关于 IX 插件形态'))
const ixNote = computed(() => (
  isEnglish.value
    ? 'The original APK bundled three tools behind one account. Inside IX each tool is its own plugin, so the portal, the account login and the unified-key screen are gone — IX owns the launcher and the model configuration. This plugin therefore only needs a server address, an access token and (if you want AI on the server) a model key.'
    : '原 APK 把三个工具装在一个应用里，共用一个账号和一个统一 Key 输入框。到了 IX，每个工具是独立插件，启动器归 IX、模型配置也归 IX，所以官网门户、账号登录、统一 Key 面板都不需要了。这个插件只剩下三样东西要填：服务器地址、接入令牌，以及（如果要服务端做 AI）给服务器的模型 Key。'
))
const footerHint = computed(() => (
  isEnglish.value
    ? 'Still stuck? Check the task log first — it usually names the exact step that failed.'
    : '还是不行？先看任务日志，它通常会直接说清是哪一步失败了。'
))
</script>

<template>
  <div class="min-h-screen bg-[#f7f9ff] text-slate-900">
    <header class="sticky top-0 z-40 border-b border-slate-200/70 bg-white/85 backdrop-blur-xl">
      <div class="mx-auto flex h-14 max-w-3xl items-center gap-3 px-4">
        <div class="flex min-w-0 flex-1 items-center gap-2">
          <BookOpen class="h-4 w-4 shrink-0 text-primary" />
          <h1 class="truncate text-[15px] font-semibold">{{ title }}</h1>
        </div>
        <LocaleToggle />
      </div>
    </header>

    <main class="mx-auto max-w-3xl space-y-8 px-4 py-6">
      <section class="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h2 class="text-sm font-semibold uppercase tracking-wide text-slate-500">{{ stepsTitle }}</h2>
        <ol class="mt-4 space-y-4">
          <li v-for="(step, index) in steps" :key="step.title" class="flex gap-3">
            <span class="mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-primary/10 text-xs font-semibold text-primary">{{ index + 1 }}</span>
            <div class="min-w-0">
              <p class="text-sm font-semibold text-slate-900">{{ step.title }}</p>
              <p class="mt-1 text-[13px] leading-relaxed text-slate-600">{{ step.body }}</p>
            </div>
          </li>
        </ol>
      </section>

      <section class="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h2 class="text-sm font-semibold uppercase tracking-wide text-slate-500">{{ faqTitle }}</h2>
        <div class="mt-3 divide-y divide-slate-100">
          <details v-for="item in faqs" :key="item.question" class="group py-3">
            <summary class="flex cursor-pointer list-none items-center justify-between gap-3 text-sm font-medium text-slate-800">
              {{ item.question }}
              <Check class="h-4 w-4 shrink-0 text-slate-300 transition group-open:text-primary" />
            </summary>
            <p class="mt-2 text-[13px] leading-relaxed text-slate-600">{{ item.answer }}</p>
          </details>
        </div>
      </section>

      <section class="rounded-2xl border border-primary/15 bg-primary/5 p-5">
        <div class="flex items-start gap-3">
          <Info class="mt-0.5 h-4 w-4 shrink-0 text-primary" />
          <div>
            <p class="text-sm font-semibold text-slate-900">{{ ixNoteTitle }}</p>
            <p class="mt-1 text-[13px] leading-relaxed text-slate-600">{{ ixNote }}</p>
          </div>
        </div>
      </section>

      <!-- No "back to workspace" button here: the IX host toolbar is the one
           and only way out of this page (same for every other plugin page). -->
      <div class="pb-6">
        <p class="flex items-center gap-2 text-xs text-slate-500">
          <LifeBuoy class="h-4 w-4" />
          {{ footerHint }}
        </p>
      </div>
    </main>
  </div>
</template>

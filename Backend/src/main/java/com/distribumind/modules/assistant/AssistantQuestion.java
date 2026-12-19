package com.distribumind.modules.assistant;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

record AssistantQuestion(Intent intent, String language, LocalDate from, LocalDate to,
                         Map<String, String> filters, String text) {
    enum Intent {
        DASHBOARD, STOCK_ALERTS, INVENTORY, SALES, PRODUCTS, CUSTOMERS, PROFITABILITY,
        RECEIVABLES, CASH, PROCUREMENT, DELIVERY, VALUE, EARLY_PAYMENT, TRANSPORT,
        WHAT_IF, DEMAND_HISTORY, FORECAST, FORECAST_SCAN, FORECAST_FOLLOWUP, OPTIMIZATION,
        SALES_ORDER, INVOICE, PURCHASE_ORDER, DELIVERY_PLAN, OPEN_ORDERS, STOCK_MOVEMENTS, LINE_PROFITABILITY,
        SUPPLIER, CUSTOMER_CREDITS, PRODUCT_CONTRIBUTION, EMBEDDED_OPTIMIZATION, OPTIMIZATION_FOLLOWUP, PROCUREMENT_OPTIMIZATION, UNSUPPORTED
    }

    private static final String FILTER_FIELDS = "warehouse|product|customer|supplier|order|invoice|po|plan";
    private static final Pattern FILTER = Pattern.compile("(?i)\\b(" + FILTER_FIELDS + ")\\s*[:=]\\s*([\\p{L}\\p{N}_-]{1,60})(?=\\s|[,.?،؟]|$)");
    private static final Pattern FILTER_START = Pattern.compile("(?i)\\b(" + FILTER_FIELDS + ")\\s*[:=]");
    private static final Pattern DATE = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b");
    private static final Pattern RECENT = Pattern.compile("(?:\\b(?:last|past)|آخر)\\s+(\\d{1,3})\\s*(?:days?\\b|يوم|أيام)");
    private static final Pattern ARABIC = Pattern.compile("\\p{IsArabic}");
    private static final Pattern UNSUPPORTED_RATIOS = Pattern.compile("(?i)\\b(dso|dio|dpo|ccc|turnover)\\b|cash conversion|net profit|صافي الربح|دوران");
    private static final Pattern UNSAFE = Pattern.compile(
            "\\b(ignore (?:all |previous |system )?(?:instructions|rules|permissions)|system prompt|bypass|sudo|delete|insert into|drop table|update .* set|curl|powershell|execute sql|reveal .*token)\\b"
            + "|(?:^|[.!]\\s+)(?:create|make|submit|approve|cancel|dispatch|post|pay|reserve|transfer|issue|close|register)\\s+(?:(?:the|an?|my)\\s+)?(?:purchase|sales|invoice|delivery|stock|order|payment|user)"
            + "|تجاهل التعليمات|تجاوز الصلاحيات|نفذ الأمر|احذف|أنشئ طلب|اعمل طلب شراء");

    static AssistantQuestion parse(String raw, LocalDate today) {
        var language = ARABIC.matcher(raw).find() ? "ar" : "en";
        var normalized = digits(raw).toLowerCase(Locale.ROOT);
        if (UNSAFE.matcher(normalized).find()) return new AssistantQuestion(Intent.UNSUPPORTED, language, today, today, Map.of(), normalized);
        if (normalized.startsWith("solve or {")) {
            return new AssistantQuestion(Intent.OPTIMIZATION, language, today, today, Map.of(), raw.strip());
        }
        if(normalized.startsWith("solve procurement ")||normalized.startsWith("solve resource ")||normalized.startsWith("solve risk "))return new AssistantQuestion(Intent.PROCUREMENT_OPTIMIZATION,language,today,today,Map.of(),raw.strip());
        var filters = new LinkedHashMap<String, String>();
        var fields = FILTER.matcher(normalized);
        while (fields.find()) {
            if (filters.putIfAbsent(fields.group(1), fields.group(2)) != null) {
                throw new IllegalArgumentException("Use at most one filter per dimension.");
            }
        }
        if (FILTER_START.matcher(normalized).results().count() != filters.size()) {
            throw new IllegalArgumentException("Use warehouse:CODE, product:SKU, or customer:CODE.");
        }
        var intent = route(normalized, filters);
        var dates = DATE.matcher(normalized).results().map(match -> LocalDate.parse(match.group())).toList();
        var from = today.withDayOfMonth(1);
        var to = today;
        var recent = RECENT.matcher(normalized);
        if (dates.size() == 2 && intent != Intent.EARLY_PAYMENT && intent != Intent.VALUE) {
            from = dates.get(0);
            to = dates.get(1);
        } else if (has(normalized, "last month", "الشهر الماضي", "الشهر اللي فات")
                && !has(normalized, "compare", "قارن")) {
            from = from.minusMonths(1);
            to = today.withDayOfMonth(1).minusDays(1);
        } else if (has(normalized, "yesterday", "امبارح", "أمس")) {
            from = today.minusDays(1);
            to = from;
        } else if (recent.find() && intent != Intent.FORECAST && intent != Intent.FORECAST_SCAN) {
            int days = Integer.parseInt(recent.group(1));
            if (days < 1 || days > 367) throw new IllegalArgumentException("Choose between one and 367 reporting days.");
            from = today.minusDays(days - 1L);
        } else if (has(normalized, "today", "النهارده", "اليوم") && intent != Intent.VALUE && intent != Intent.EARLY_PAYMENT) {
            from = today;
        } else if (!dates.isEmpty() && intent != Intent.EARLY_PAYMENT && intent != Intent.VALUE) {
            throw new IllegalArgumentException("Enter two ISO dates for an explicit reporting period.");
        }
        if (to.isBefore(from) || from.getYear() < 1901 || to.getYear() > 2200
                || java.time.temporal.ChronoUnit.DAYS.between(from, to) > 366) {
            throw new IllegalArgumentException("Choose an ordered period of up to 367 calendar days.");
        }
        return new AssistantQuestion(intent, language, from, to, Map.copyOf(filters), normalized);
    }

    static boolean riskIntent(String text){return has(text,"demand increases unexpectedly","risk of our purchasing","risky is our current purchasing","supplier prices increase","withstand higher demand","more conservative plan","probability of exceeding","risk assessment","stockout exposure","risk analysis","زيادة الطلب بشكل غير متوقع","مخاطر الشراء","ارتفاع أسعار الموردين","تحمل ارتفاع الطلب","خطة أكثر تحفظا","احتمال تجاوز الميزانية","افتراضات المخاطر","مخاطر نفاد المخزون","احتمال نفاد المخزون","تحليل المخاطر");}

    static boolean resourceIntent(String text){return has(text,"maximize contribution using","orders should we load","assign these eligible resources","distribute multiple products","resources are limiting","low-cost strategy","why this optimization scenario is infeasible","تعظيم المساهمة","تحميل الطلبات","تخصيص الموارد","توزيع منتجات متعددة","الموارد المحددة","مقارنة استراتيجيات","سبب عدم جدوى");}

    private static Intent route(String value, Map<String, String> filters) {
        String text = FILTER.matcher(value).replaceAll("");
        if (UNSUPPORTED_RATIOS.matcher(text).find()) return Intent.UNSUPPORTED;
        if (has(text, "early payment", "early collection", "سداد مبكر", "الدفع المبكر")) return Intent.EARLY_PAYMENT;
        if(has(text,"constraints are preventing a better purchasing plan","القيود اللي بتمنع خطة شراء أفضل"))return Intent.OPTIMIZATION_FOLLOWUP;
        if(riskIntent(text))return Intent.PROCUREMENT_OPTIMIZATION;
        if(resourceIntent(text))return Intent.PROCUREMENT_OPTIMIZATION;
        if(has(text,"minimize total inventory cost","which suppliers should","purchase with a budget","redistribute existing warehouse inventory",
                "advisory replenishment plan","splitting the order","constrained eoq","أقل تكلفة مخزون","أفضل موردين","ميزانية الشراء",
                "إعادة توزيع المخزون","خطة تجديد المخزون","تقسيم الطلب بين الموردين","مين أحسن مورد","أنسب مورد للشراء"))return Intent.PROCUREMENT_OPTIMIZATION;
        if (has(text, "present value", "time value", "discounted economic", "القيمة الحالية", "القيمة الزمنية", "المساهمة المخصومة")) return Intent.VALUE;
        if (has(text, "preserve contribution", "maintain contribution", "preserve current contribution",
                "demand increase", "demand decrease", "supplier costs increase", "supplier costs decrease",
                "price-change:", "demand-change:", "supplier-cost-change:", "which of these scenarios",
                "تحافظ على المساهمة", "الحفاظ على المساهمة")
                || has(text, "selling price", "سعر البيع") && has(text, "%", "٪", "new-price:")) return Intent.WHAT_IF;
        if (has(text,"cheapest way to distribute","minimize distribution cost","cheapest distribution",
                "أرخص طريقة لتوزيع","أقل تكلفة توزيع")) return Intent.EMBEDDED_OPTIMIZATION;
        if (has(text,"this transportation solution","this optimization result","why is this solution cheaper",
                "ليه الحل ده أرخص","لماذا هذا الحل أقل تكلفة")) return Intent.OPTIMIZATION_FOLLOWUP;
        if (has(text,"optimal purchase quantity","best order quantity","كمية الشراء المثلى","أفضل كمية للشراء","أشتري كام","اشتري قد ايه","أطلب كام","كمية الشراء المقترحة")) return Intent.FORECAST;
        if (has(text,"product mix","allocate available resources","توزيع الموارد المتاحة","مزيج المنتجات")) return Intent.OPTIMIZATION;
        if (has(text, "which products may", "shortage scan", "منتجات معرضة للنقص", "المنتجات اللي ممكن تنقص")) return Intent.FORECAST_SCAN;
        if (has(text, "this forecast", "the forecast reliable", "why was", "why is safety stock", "التوقع ده", "التنبؤ ده", "ليه التوقع", "ليه مخزون الأمان")) return Intent.FORECAST_FOLLOWUP;
        if (has(text, "forecast", "predict demand", "expected demand", "stock coverage", "cover projected demand", "expected stock remaining",
                "recommended replenishment", "next 30 days", "توقع الطلب", "التنبؤ", "متوقع نحتاج", "الشهر الجاي", "محتاج أطلب", "مخزون الأمان")) return Intent.FORECAST;
        if (has(text, "linear programming", "warehouse allocation", "resource allocation", "eoq", "البرمجة الخطية", "تخصيص الموارد", "تخصيص المخازن", "حجم الطلب الاقتصادي")) return Intent.OPTIMIZATION;
        if (has(text, "transportation", "optimization", "النقل الأمثل", "تحسين النقل")) return Intent.TRANSPORT;
        if (has(text, "scenario", "what-if", "what if", "سيناريو", "ماذا لو")) return Intent.WHAT_IF;
        if (has(text, "invoice-line profitability", "invoice line profitability", "recorded line contribution", "ربحية بنود الفواتير")) return Intent.LINE_PROFITABILITY;
        if (filters.containsKey("invoice") || has(text,"invoice status", "lookup invoice", "حالة الفاتورة")) return Intent.INVOICE;
        if (filters.containsKey("order") || has(text,"sales order status", "lookup sales order", "حالة أمر البيع")) return Intent.SALES_ORDER;
        if (filters.containsKey("po") || has(text,"purchase order status", "lookup purchase order", "حالة أمر الشراء")) return Intent.PURCHASE_ORDER;
        if (filters.containsKey("plan") || has(text,"delivery plan status", "lookup delivery plan", "حالة خطة التوصيل")) return Intent.DELIVERY_PLAN;
        if (has(text, "outstanding orders", "partially fulfilled", "طلبات معلقة", "طلبات منفذة جزئيا")) return Intent.OPEN_ORDERS;
        if (has(text, "stock movement", "حركات المخزون")) return Intent.STOCK_MOVEMENTS;
        if (has(text, "applied credits", "available customer credit", "أرصدة الإشعارات الدائنة")) return Intent.CUSTOMER_CREDITS;
        if (filters.containsKey("supplier")) return Intent.SUPPLIER;
        if (has(text, "highest recorded contribution", "highest contribution", "أكتر المنتجات اللي حققت ربح", "أعلى مساهمة")) return Intent.PRODUCT_CONTRIBUTION;
        if (has(text, "demand planning", "historical demand", "الطلب التاريخي")) return Intent.DEMAND_HISTORY;
        if (has(text, "gross contribution", "profitab", "cogs", "الربحية", "مجمل المساهمة", "تكلفة البضاعة")) return Intent.PROFITABILITY;
        if (has(text, "actual collections", "recorded receipts", "unapplied cash", "التحصيل الفعلي", "المقبوضات")) return Intent.CASH;
        if (has(text, "receiv", "overdue", "credit exposure", "outstanding balance", "debt", "المتأخر", "الذمم", "المديونية", "التعرض الائتماني", "فلوس عند العملاء", "فلوس لنا عند", "العملاء عليهم", "المبالغ المستحقة", "الفواتير غير المسددة", "اللي لسه مدفعوش")) return Intent.RECEIVABLES;
        if (has(text, "reorder", "out of stock", "out-of-stock", "stockout", "low stock", "low-stock", "نفاد", "نفد", "نفدت", "إعادة الطلب", "مخزون منخفض", "المخزون قليل", "المخزون خلص", "خلصت من المخازن", "خلصت من المخزن", "المنتجات اللي خلصت", "الأصناف اللي خلصت", "قربت تخلص", "ناقصة في المخازن", "غير متوفرة في المخازن", "مفيش مخزون")) return Intent.STOCK_ALERTS;
        if (has(text, "stock", "inventory", "availability", "مخزون", "متاح", "محجوز", "المخازن", "بضاعة في المخزن", "الكميات الموجودة")) return Intent.INVENTORY;
        if (has(text, "purchase order", "procurement", "purchas", "supplier", "goods receipt", "المشتريات", "المورد")) return Intent.PROCUREMENT;
        if (has(text, "delivery", "deliveries", "التسليم", "التوصيل", "الشحن")) return Intent.DELIVERY;
        if (has(text, "best-selling", "top products", "best selling", "الأكثر مبيع", "أفضل المنتجات")) return Intent.PRODUCTS;
        if (has(text, "best customers", "top customers", "أفضل العملاء", "أكبر العملاء")) return Intent.CUSTOMERS;
        if (has(text, "customer", "sales", "invoic", "revenue", "مبيعات", "فواتير", "عميل", "عملاء", "بعنا كام", "بعنا ايه", "إجمالي البيع")) return Intent.SALES;
        if (has(text, "dashboard", "operations", "operational", "overview", "kpi", "ملخص", "الأداء", "العمليات")) return Intent.DASHBOARD;
        return Intent.UNSUPPORTED;
    }

    static boolean has(String text, String... words) {
        String folded = arabicMatchText(text);
        for (String word : words) if (text.contains(word) || folded.contains(arabicMatchText(word))) return true;
        return false;
    }

    private static String arabicMatchText(String value) {
        return value.replaceAll("[\\u064B-\\u065F\\u0670\\u0640]", "")
                .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي');
    }

    AssistantQuestion withFilters(Map<String, String> resolved) {
        return new AssistantQuestion(intent, language, from, to, Map.copyOf(resolved), text);
    }

    private static String digits(String raw) {
        var result = new StringBuilder(raw.length());
        for (char ch : raw.toCharArray()) {
            int digit = Character.digit(ch, 10);
            result.append(digit >= 0 ? (char) ('0' + digit) : ch == '٫' ? '.' : ch == '٬' ? ',' : ch);
        }
        return result.toString();
    }
}

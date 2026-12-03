# DistribuMind --- Features Documentation & Team Task Distribution

> **المصدر:** DistribuMind - Project Documentation.pdf\
> **الغرض:** توثيق الـ Features ووصف وظيفة كل واحدة، ثم اقتراح تقسيم
> عملي للشغل على فريق مكوّن من 6 أشخاص: 4 Backend، و1 Frontend، و1 AI.

------------------------------------------------------------------------

# الجزء الأول: شرح جميع الـ Features

## 1. Authentication & Role-Based Access Control

**الأولوية:** Must

مسؤولة عن تسجيل دخول المستخدمين والتحكم في صلاحياتهم داخل النظام.

-   تسجيل الدخول والخروج.
-   التحقق من بيانات المستخدم.
-   إنشاء وإدارة الـ session أو access token.
-   منع المستخدم من الوصول إلى صفحات أو عمليات غير مسموح له بها.
-   ربط كل مستخدم بدور وظيفي وصلاحياته.

**مثال:** موظف المخزن يستطيع تسجيل استلام البضاعة، لكنه لا يستطيع تغيير
صلاحيات المستخدمين أو اعتماد تجاوز ائتماني مخصص للمدير.

## 2. User & Role Management

**الأولوية:** Must

إدارة حسابات الموظفين والأدوار الوظيفية.

-   إنشاء حساب مستخدم وعرضه وتعديله أو تعطيله.
-   إنشاء الأدوار مثل Admin وManager وWarehouse Officer.
-   تعيين دور أو أكثر للمستخدم حسب التصميم المعتمد.
-   تحديد العمليات المسموح بها لكل دور.

## 3. Product, Category, Unit & SKU Management

**الأولوية:** Must

إدارة كتالوج المنتجات التي تتعامل فيها الشركة.

-   إضافة المنتجات وتعديلها وعرضها وتعطيلها.
-   تنظيم المنتجات داخل Categories.
-   تحديد وحدة القياس لكل منتج، مثل قطعة أو كرتونة أو كيلو.
-   إعطاء كل منتج SKU فريدًا للتعرف عليه.
-   منع تكرار SKU.
-   تحديد حالة المنتج Active أو Inactive.

**مثال:** منتج اسمه Product A، ورقمه SKU-1001، ووحدة قياسه Carton،
وينتمي إلى Category معينة.

## 4. Supplier Management

**الأولوية:** Must

إدارة بيانات الموردين الذين تشتري منهم الشركة المنتجات.

-   إضافة المورد وعرض بياناته وتعديلها أو تعطيله.
-   تخزين بيانات التواصل.
-   عرض أوامر الشراء المرتبطة بالمورد.
-   متابعة تاريخ التعاملات الشرائية معه.

## 5. Purchase Order Management

**الأولوية:** Must

إنشاء وإدارة أوامر الشراء التي ترسلها الشركة إلى الموردين.

-   إنشاء Purchase Order واختيار المورد.
-   إضافة المنتجات والكميات المطلوبة.
-   تسجيل تكلفة الوحدة المتفق عليها.
-   حساب إجماليات الطلب على الـ Backend.
-   إدارة حالات أمر الشراء مثل Draft وSubmitted وApproved وCancelled وفق
    انتقالات الحالة المعتمدة.
-   تعديل أو إلغاء الطلب وفق الصلاحيات والحالة.

**مثال:** الشركة تطلب 500 قطعة من مورد. يتم إنشاء أمر شراء يوضح المنتج
والكمية وسعر الوحدة والإجمالي.

## 6. Goods Receiving

**الأولوية:** Must

تسجيل البضاعة التي وصلت فعليًا من المورد وربطها بأمر الشراء.

-   إنشاء Goods Receipt مرتبط بـ Purchase Order.
-   تسجيل الكمية المستلمة لكل منتج.
-   دعم الاستلام على دفعات؛ فقد يصل جزء من الكمية أولًا والباقي لاحقًا.
-   التحقق من الكميات المستلمة وفق سياسة السماح بالزيادة أو منعها.
-   عند ترحيل الاستلام Post، يتم تسجيل حركة مخزون وتحديث رصيد المخزن.

**مثال:** أمر الشراء يحتوي على 500 قطعة، لكن المورد أرسل 400 فقط. يسجل
النظام 400 ككمية مستلمة ويظل المتبقي مفتوحًا للاستلام لاحقًا.

## 7. Warehouse Management

**الأولوية:** Must

إدارة مخازن الشركة ومواقعها.

-   إضافة المخازن وعرضها وتعديلها وتعطيلها.
-   تخزين بيانات وموقع كل مخزن.
-   عرض المنتجات والكميات الموجودة في كل مخزن.
-   منع استقبال معاملات جديدة في مخزن غير نشط.
-   عدم السماح بتعطيل مخزن لديه مخزون قبل معالجة هذا المخزون، مثل نقله
    أو تسويته.

## 8. Stock Ledger & Inventory Balances

**الأولوية:** Must

تسجيل كل حركة تحدث على المخزون ومعرفة الرصيد الحالي لكل منتج في كل مخزن.

-   تسجيل حركات الاستلام والصرف والتحويل والمرتجعات والتسويات.
-   عرض سجل الحركات Stock Movements.
-   عرض الرصيد الحالي Stock Balance لكل منتج ومخزن.
-   الاحتفاظ بسجل الحركات المرحلة وعدم تعديلها أو حذفها بصمت.
-   تصحيح الأخطاء عن طريق حركة عكسية أو Adjustment موثق بسبب.
-   تحديث الحركات والأرصدة بشكل آمن داخل Database Transactions.

**مثال:** استلام 100 قطعة يضيف حركة موجبة، وصرف 20 قطعة لطلب بيع يضيف
حركة سالبة، فيصبح الرصيد 80 قطعة.

## 9. Stock Transfers

**الأولوية:** Must

نقل كمية من منتج بين مخزنين تابعين للشركة.

-   إنشاء Transfer وتحديد المخزن المصدر والوجهة.
-   إضافة المنتجات والكميات المطلوب نقلها.
-   تسجيل حالة التحويل.
-   خصم الكمية من المصدر وإضافتها إلى الوجهة في مراحل الترحيل المحددة.
-   منع اختيار نفس المخزن كمصدر ووجهة.
-   الاحتفاظ بسجل واضح لحركة النقل.

**مثال:** نقل 30 قطعة من مخزن القاهرة إلى مخزن الإسكندرية.

## 10. Reorder Levels & Low-Stock Alerts

**الأولوية:** Should

تحديد الحد الأدنى المطلوب من كل منتج في كل مخزن وإظهار تنبيه عند انخفاض
الكمية.

-   تحديد Reorder Threshold للمنتج في المخزن.
-   مقارنة الكمية المتاحة بالحد المحدد.
-   إظهار Low-Stock Alert عندما تصل الكمية إلى الحد أو تقل عنه.
-   مساعدة مسؤول المشتريات على معرفة المنتجات التي تحتاج إلى إعادة طلب.

**مثال:** الحد الأدنى 20 قطعة، والرصيد المتاح أصبح 15 قطعة؛ يظهر تنبيه
انخفاض المخزون.

## 11. Customer Management

**الأولوية:** Must

إدارة العملاء التجاريين الذين تبيع لهم الشركة B2B.

-   إضافة العميل وعرض بياناته وتعديلها أو تعطيله.
-   تخزين بيانات التواصل والحالة.
-   تحديد Credit Limit للعميل.
-   تعيين Sales Representative مسؤول عنه.
-   عرض ملخص حساب العميل وطلباته السابقة ومدفوعاته حسب الصلاحيات.

## 12. Sales Representative Management

**الأولوية:** Must ضمن إدارة العملاء والمبيعات

إدارة مندوبي المبيعات وربطهم بالعملاء.

-   تسجيل المستخدمين الذين يعملون كمندوبي مبيعات.
-   تعيين العملاء لكل مندوب.
-   إتاحة متابعة العملاء والطلبات المخصصة للمندوب وفق صلاحياته.
-   إظهار الطلبات وحالة التعامل مع العملاء المسؤول عنهم.

## 13. Wholesale Price Lists & Customer-Specific Pricing

**الأولوية:** Must

إدارة أسعار بيع المنتجات بالجملة، مع إمكانية تخصيص أسعار لعملاء معينين.

-   إنشاء Price Lists.
-   إضافة المنتجات والأسعار إلى قائمة الأسعار.
-   إنشاء أسعار عامة أو قوائم مرتبطة بعميل معين.
-   تحديد السعر المناسب عند إنشاء Order Line حسب قاعدة التسعير النشطة.
-   السماح بتعديل السعر يدويًا فقط للمستخدم المصرح له.
-   تسجيل أي Price Override في سجل المراجعة Audit.

**مثال:** السعر العام لمنتج 100 جنيه، لكن عميلًا معينًا لديه سعر خاص 90
جنيهًا.

## 14. B2B Sales Orders

**الأولوية:** Must

إنشاء وإدارة طلبات البيع التي يقدمها العملاء التجاريون للشركة.

-   إنشاء Sales Order وربطه بالعميل.
-   إضافة المنتجات والكميات والأسعار.
-   تطبيق الخصومات على مستوى المنتج أو الطلب وفق القواعد.
-   حساب الإجماليات على الـ Backend.
-   عرض تحذيرات المخزون والائتمان.
-   إدارة حالات الطلب مثل التأكيد أو الإلغاء أو التجهيز وفق قواعد
    النظام.

**مثال:** عميل يطلب 50 قطعة من Product A و100 قطعة من Product B؛ يتم
تسجيل المنتجات والكميات والأسعار في طلب واحد.

## 15. Customer Credit Limits & Credit Exposure

**الأولوية:** Must

متابعة الحد الائتماني المسموح به لكل عميل ومقارنته بالتزاماته الحالية.

-   تحديد Credit Limit لكل عميل.
-   حساب Credit Exposure وفق السياسة المعتمدة.
-   إظهار حالة العميل الائتمانية قبل تأكيد الطلب.
-   التحذير أو منع تأكيد الطلب إذا تجاوز العميل الحد المسموح وفق سياسة
    الشركة.
-   إتاحة Credit Override للمدير أو الدور المصرح له.
-   تسجيل أي تجاوز وسببه في Audit Trail.

قد يشمل حساب التعرض الائتماني الفواتير غير المسددة والطلبات المؤكدة التي
لم تصدر لها فواتير بعد، إذا تم تفعيل هذه السياسة.

## 16. Sales Order Fulfillment & Stock Reservation/Issue

**الأولوية:** Must

تنفيذ طلب البيع وتجهيز المنتجات من المخزن.

-   تحديد المخزن الذي سيتم الصرف منه.
-   التحقق من الكمية المتاحة أو المحجوزة.
-   حجز الكمية عند استخدام نظام الحجز.
-   تسجيل الكمية التي تم صرفها فعليًا.
-   تحديث Stock Ledger بعد ترحيل الصرف.
-   منع تنفيذ كمية أكبر من الكمية المتبقية في الطلب أو المتاحة بالمخزون.
-   التعامل مع إلغاء الطلب وإطلاق الكميات المحجوزة عند الحاجة.

**مثال:** طلب العميل 100 قطعة، لكن المتاح 70 فقط. يمنع النظام الصرف
الزائد، ولا يسمح بالـ Backorder إلا إذا كانت السياسة تسمح بذلك.

## 17. Invoices Management

**الأولوية:** Must

إنشاء فواتير البيع ومتابعة مواعيد استحقاقها وأرصدتها.

-   إنشاء فاتورة مرتبطة بطلب البيع.
-   حساب إجمالي الفاتورة على الـ Backend.
-   تسجيل تاريخ الإصدار والاستحقاق.
-   إصدار الفاتورة أو إلغاؤها وفق الصلاحيات والحالة.
-   حساب المبلغ المتبقي بعد المدفوعات والـ Credit Notes المعتمدة.

**المعادلة:**

`Invoice Outstanding = Invoice Total - Allocated Payments - Approved Credit Notes`

## 18. Customer Payments

**الأولوية:** Must

تسجيل المبالغ التي يدفعها العملاء للشركة.

-   تسجيل Payment جديد.
-   تحديد العميل والمبلغ والتاريخ وطريقة التسجيل المتفق عليها.
-   التحقق من صحة المبلغ.
-   الاحتفاظ بسجل المدفوعات.
-   تحديث المبالغ المستحقة على العميل.

النظام يسجل المدفوعات يدويًا في نطاق المشروع؛ لا يتضمن Payment Gateway أو
معالجة بيانات البطاقات.

## 19. Payment Allocation

**الأولوية:** Must

توزيع دفعة العميل على فاتورة واحدة أو أكثر.

-   ربط Payment بالفواتير التي يسددها.
-   السماح بالسداد الجزئي.
-   التحقق من عدم تخصيص مبلغ غير صحيح أو يتجاوز الرصيد المسموح وفق
    السياسة.
-   تحديث Outstanding Balance لكل فاتورة.
-   إظهار المبالغ التي ما زالت مستحقة.

**مثال:** عميل دفع 10,000 جنيه؛ يتم تخصيص 6,000 للفاتورة الأولى و4,000
للفاتورة الثانية.

## 20. Receivables Management

**الأولوية:** Must ضمن المتابعة المالية والتحليلات

متابعة الأموال التي ما زال العملاء مدينين بها للشركة.

-   عرض أرصدة العملاء المستحقة.
-   معرفة الفواتير غير المسددة.
-   تحديد الفواتير المتأخرة.
-   تجميع المديونيات حسب مدة التأخير Receivables Aging.
-   مساعدة الإدارة والمالية على متابعة التحصيل.

## 21. Vehicle & Fleet Management

**الأولوية:** Should

إدارة سيارات التوصيل المتاحة للشركة.

-   إضافة المركبات وتعديل بياناتها وعرضها.
-   تسجيل رقم اللوحة Registration Number.
-   تحديد سعة المركبة Capacity.
-   تحديد حالة المركبة Active أو Inactive.
-   منع تعيين مركبة غير نشطة.
-   استخدام سعة المركبة للتحقق من إمكانية تحميل طلبات خطة التوصيل.

## 22. Delivery Planning & Vehicle/Driver Assignment

**الأولوية:** Should

إنشاء خطط توصيل وربط الطلبات بالسيارات والسائقين.

-   إنشاء Delivery Plan بتاريخ محدد.
-   إضافة الطلبات أو محطات التسليم Stops.
-   تحديد ترتيب المحطات يدويًا.
-   تعيين Vehicle وDriver.
-   التحقق من سعة المركبة وإظهار تحذير عند تجاوزها.
-   تجهيز الخطة للإرسال Dispatch.

**ملاحظة:** المشروع يدعم التخطيط الأساسي وترتيب المحطات، وليس Advanced
Route Optimization.

## 23. Delivery Status & Proof of Delivery

**الأولوية:** Should

متابعة حالة عملية التوصيل وتسجيل إتمامها.

-   تحديث حالة خطة التوصيل أو محطة التسليم وفق انتقالات مسموح بها.
-   تسجيل التوقيتات المرتبطة بتغيير الحالة.
-   تسجيل Proof-of-Delivery Reference عند توفره.
-   معرفة الطلبات التي تم توصيلها أو التي ما زالت قيد التنفيذ.
-   استخدام البيانات في حساب On-Time Delivery.

## 24. Customer Returns & Inspection/Disposition

**الأولوية:** Must

إدارة المنتجات التي يعيدها العميل بعد البيع.

-   إنشاء Return مرتبط بعملية بيع أو فاتورة أصلية.
-   تسجيل المنتجات والكميات المرتجعة.
-   فحص المنتجات وتحديد نتيجة الفحص.
-   تصنيف المنتج إلى:
    -   **Restockable:** صالح للعودة إلى المخزون.
    -   **Damaged:** تالف.
    -   **Rejected:** مرفوض ولا يعود للمخزون.
-   اعتماد أو استلام المرتجع وفق الصلاحيات.
-   تحديث المخزون فقط للكميات التي يسمح بإعادتها.
-   منع إرجاع كمية أكبر من الكمية التي تم بيعها، إلا إذا وُجد إجراء
    استثنائي معتمد.

## 25. Credit Notes

**الأولوية:** جزء داعم لمعالجة المرتجعات والفواتير

إنشاء إشعار دائن لتخفيض المبلغ المستحق على العميل بعد اعتماد مرتجع أو
تسوية مسموح بها.

-   ربط Credit Note بالفاتورة أو عملية البيع الأصلية.
-   تسجيل القيمة المعتمدة.
-   خصم القيمة من رصيد الفاتورة وفق القواعد.
-   الاحتفاظ بسجل يوضح سبب التعديل.

## 26. Demand Planning

**الأولوية:** Could

تلخيص الطلب التاريخي على المنتجات واقتراح كميات إعادة الشراء.

-   تحليل بيانات المبيعات السابقة.
-   اختيار الفترة الزمنية التي سيتم تحليلها.
-   حساب ملخص الطلب بالطريقة المحددة، مثل المتوسط التاريخي.
-   إظهار طريقة الحساب والفترة المستخدمة.
-   تقديم Replenishment Suggestion لمساعدة مسؤول المشتريات.

**مهم:** النسخة الأولى لا تتضمن Machine Learning Forecasting، ولا تضمن
أن التوقع سيطابق الطلب الفعلي.

## 27. Profitability Analysis

**الأولوية:** Must

تحليل ربحية المنتجات والطلبات والعملاء بدل الاكتفاء بمعرفة قيمة
المبيعات.

-   حساب Revenue.
-   حساب Discounts.
-   حساب Cost of Goods Sold.
-   حساب Gross Profit.
-   إظهار Gross Margin.
-   إمكانية توزيع تكاليف التوصيل والمرتجعات عند حساب Contribution
    Margin.
-   عرض الربحية على مستوى Product وOrder وCustomer.
-   توضيح طريقة احتساب التكلفة وتوزيع المصروفات.

**معادلات أساسية:**

`Gross Profit = Net Sales - Cost of Goods Sold`

`Gross Margin % = Gross Profit / Net Sales * 100`

## 28. KPI Dashboard

**الأولوية:** Must

لوحة تحكم تعرض مؤشرات الأداء التشغيلية والمالية في مكان واحد.

المؤشرات المحددة في الوثيقة:

-   **Sales Revenue:** إجمالي صافي المبيعات خلال فترة محددة.
-   **Gross Profit:** صافي المبيعات ناقص تكلفة البضاعة المباعة.
-   **Gross Margin %:** نسبة الربح الإجمالي إلى صافي المبيعات.
-   **Inventory Turnover:** معدل دوران المخزون.
-   **Stockout Frequency:** عدد مرات نفاد المخزون لكل منتج/مخزن.
-   **On-Time Delivery %:** نسبة عمليات التوصيل المكتملة في الموعد.
-   **Average Delivery Cost:** متوسط تكلفة التوصيل لكل عملية مكتملة.
-   **Receivables Aging:** توزيع المبالغ المستحقة حسب مدة التأخير.
-   **Return Rate:** نسبة الكميات أو القيمة المرتجعة إلى المباعة.
-   **Forecast vs Actual:** مقارنة الطلب الفعلي بخطة الطلب.

تدعم لوحة التحكم التصفية حسب التاريخ والمخزن، ويجب أن يكون تعريف كل KPI
واضحًا للمستخدم.

## 29. What-If Scenario Engine

**الأولوية:** Must

محرك حسابات يسمح للمدير بتجربة قرار افتراضي ومقارنة نتائجه بالوضع الحالي
قبل تنفيذ القرار.

السيناريوهات المحددة في المشروع:

### 29.1 Open a New Warehouse

محاكاة فتح مخزن جديد.

**Inputs:** - Setup Cost. - Rent. - Expected Stock Allocation. - Service
Area.

**Outputs to compare:** - Delivery Time Estimate. - Handling Cost. -
Stock Availability. - Contribution Margin.

### 29.2 Change Wholesale Prices

محاكاة تغيير أسعار البيع بالجملة.

**Inputs:** - المنتجات المستهدفة. - السعر القديم والجديد. - افتراض
التغير المتوقع في الطلب.

**Outputs to compare:** - Revenue. - Gross Profit. - Margin. - Estimated
Order Volume.

### 29.3 Buy Larger Quantities

محاكاة شراء كميات أكبر من المورد.

**Inputs:** - Purchase Quantity. - Unit Cost Tiers. - Holding Cost. -
Expected Demand.

**Outputs to compare:** - Purchase Spend. - Average Cost. - Inventory
Value. - Estimated Stockout/Overstock Exposure.

### 29.4 Add Delivery Vehicles

محاكاة إضافة سيارات توصيل جديدة.

**Inputs:** - عدد السيارات. - Acquisition أو Lease Cost. - Operating
Cost. - Capacity.

**Outputs to compare:** - Delivery Capacity. - Cost per Delivery. -
On-Time Capacity Estimate.

### 29.5 Increase Customer Credit

محاكاة زيادة الحد الائتماني لعميل.

**Inputs:** - Credit Limit الجديد. - Current Balance. - Expected Sales
Uplift. - Payment Delay Assumption.

**Outputs to compare:** - Credit Exposure. - Overdue Risk Indicator. -
Estimated Sales. - Cash Collection Impact.

### 29.6 Change Supplier

محاكاة تغيير المورد الحالي.

**Inputs:** - Supplier Unit Cost. - Lead Time. - Reliability
Assumption. - Quality/Return Assumption.

**Outputs to compare:** - Landed Cost Estimate. - Replenishment Lead
Time. - Potential Service Impact.

## 30. Baseline vs Scenario Comparison

**الأولوية:** Must، وهي جزء أساسي من الـ What-If Engine.

مقارنة الوضع الحالي للشركة بالسيناريو الافتراضي.

-   اختيار Baseline Period.
-   تحميل المؤشرات الحالية من بيانات ERP المرحلة.
-   إدخال افتراضات السيناريو.
-   التحقق من صحة المدخلات.
-   حساب مؤشرات السيناريو باستخدام Formulas موثقة وذات Version.
-   عرض Baseline وScenario.
-   عرض الفرق بالقيمة Absolute Delta.
-   عرض نسبة التغير Percentage Delta.
-   حفظ المدخلات والافتراضات ووقت Data Snapshot والنتائج.

**قاعدة مهمة:** نتائج What-If تقديرية ولا تغير المخزون أو الفواتير أو
الطلبات الفعلية.

## 31. AI Scenario Explanation

**الأولوية:** Should

شرح نتائج السيناريوهات بلغة طبيعية باستخدام Claude API عن طريق خدمة
Python/FastAPI.

-   استقبال نتائج الحسابات من Backend.
-   شرح الفرق بين Baseline وScenario.
-   توضيح أهم النتائج والافتراضات التي يجب مراجعتها.
-   إظهار النص تحت علامة **AI-generated explanation**.
-   حفظ الشرح بجانب السيناريو.
-   السماح بإعادة المحاولة إذا فشل طلب الشرح.

**حدود دور AI:** الحسابات الرقمية تتم في Spring Boot، وليس داخل نموذج
اللغة. والـ AI لا يكتب في جداول العمليات ولا يعتمد قرارات ولا ينفذ
تغييرات في بيانات الشركة.

## 32. KPI Summary باستخدام AI

**الأولوية:** ضمن طبقة AI المقترحة

تلخيص مؤشرات لوحة التحكم في فقرة مفهومة للإدارة.

-   استقبال مؤشرات مجمعة للفترة المحددة.
-   تلخيص الأداء العام.
-   توضيح المؤشرات التي تحسنت أو تراجعت.
-   عدم اختراع أرقام أو معلومات غير موجودة في البيانات المرسلة.

## 33. Demand Insights باستخدام AI

**الأولوية:** ضمن طبقة AI المقترحة

شرح نتائج خطة الطلب واقتراحات إعادة الشراء.

-   شرح الفترة وطريقة حساب الطلب.
-   توضيح سبب ظهور اقتراح إعادة الشراء.
-   شرح حدود الافتراضات والبيانات التاريخية.
-   عدم تقديم النتائج كتوقع مؤكد للمستقبل.

## 34. Audit Trail

**الأولوية:** Should

تسجيل العمليات المهمة التي تحدث داخل النظام لأغراض المراجعة والمساءلة.

كل Audit Event يجب أن يوضح قدر الإمكان:

-   المستخدم الذي نفذ العملية Actor.
-   وقت التنفيذ Timestamp.
-   نوع الكيان المتأثر Entity.
-   نوع العملية Action.
-   ملخص التغيير.

يشمل ذلك العمليات المهمة مثل إنشاء أو تعديل أو ترحيل أو إلغاء المعاملات،
وتغييرات الأسعار والائتمان والفواتير والمدفوعات والمخزون.

## 35. In-App Notifications

**الأولوية:** ضمن النطاق الأساسي للتنبيهات داخل التطبيق

إظهار تنبيهات للمستخدمين عن الأحداث المهمة.

-   Low Stock Alerts.
-   Overdue Invoice Alerts.
-   عرض التنبيه للمستخدم أو الدور المناسب.
-   حفظ التنبيهات داخل النظام.

إرسال Email Notifications اختياري وليس شرطًا في النسخة الأولى.

------------------------------------------------------------------------

# الجزء الثاني: Features مساندة وجودة النظام

هذه ليست Modules تجارية مستقلة، لكنها متطلبات تقنية يجب تنفيذها أثناء
تطوير الـ Features.

## 1. Data Validation

التحقق من صحة البيانات قبل حفظها، مثل منع الكميات السالبة أو SKU المكرر
أو التواريخ غير الصحيحة.

## 2. Database Transactions & Data Integrity

تنفيذ العمليات الحساسة داخل Transactions، خصوصًا استلام المخزون والتحويل
والصرف والمدفوعات والمرتجعات، لضمان عدم حفظ نصف العملية عند حدوث خطأ.

## 3. Concurrency Control

منع حدوث تعارض عند تنفيذ أكثر من عملية على نفس المخزون في الوقت نفسه،
مثل طلبين يحاولان صرف آخر كمية متاحة.

## 4. Centralized Error Handling

توحيد شكل رسائل الأخطاء والاستجابات التي يرجعها الـ Backend للـ
Frontend.

## 5. Search, Filtering, Sorting & Pagination

توفير البحث والتصفية والترتيب وتقسيم النتائج إلى صفحات في الجداول
الكبيرة، ويفضل أن تتم Pagination من جهة الخادم.

## 6. API Documentation

توثيق REST APIs باستخدام OpenAPI/Swagger والاتفاق على شكل Request
وResponse قبل ربط الواجهة.

## 7. Automated Testing

-   Unit Tests لقواعد العمل.
-   Integration Tests للتأكد من تكامل الـ API وقاعدة البيانات.
-   اختبارات للحالات الاستثنائية مثل نقص المخزون وتجاوز الائتمان.
-   اختبارات لخدمة AI والـ Fallback.

## 8. Backup & Recovery

توفير طريقة موثقة لعمل Backup لقاعدة البيانات واستعادتها.

## 9. AI Timeout & Fallback

إذا تعذر الوصول إلى Claude أو حدث Timeout، تظل نتائج الحسابات الأساسية
ظاهرة، ويظهر أن الشرح غير متاح مع إمكانية إعادة المحاولة.

## 10. Responsive Frontend & UI States

الواجهة يجب أن تدعم الشاشات المختلفة، وتوضح حالات Loading وEmpty
وValidation وSuccess وError.

------------------------------------------------------------------------

# الجزء الثالث: تقسيم الشغل المقترح على 6 أشخاص

## نظرة عامة على الفريق

  -----------------------------------------------------------------------
  الشخص                   التخصص                  المسؤولية الرئيسية
  ----------------------- ----------------------- -----------------------
  Backend 1               Spring Boot / Database  Project Setup, Auth,
                                                  Roles, Audit,
                                                  Notifications,
                                                  Delivery, Fleet,
                                                  Returns

  Backend 2               Spring Boot / Database  Catalog, Suppliers,
                                                  Procurement,
                                                  Warehouses, Inventory,
                                                  Demand Planning,
                                                  Analytics Queries

  Backend 3               Spring Boot / Database  Customers, Pricing,
                                                  Sales Orders, Credit,
                                                  Fulfillment

  Backend 4               Spring Boot / Database  Finance, Profitability,
                                                  What-If Scenario Engine

  Frontend 1              React                   جميع صفحات وواجهات
                                                  النظام وربطها بالـ APIs

  AI 1                    Python / FastAPI /      AI Service, Scenario
                          Claude                  Explanation, KPI
                                                  Summary, Demand
                                                  Insights
  -----------------------------------------------------------------------

هذا التقسيم مبني على تقسيم الـ Backend المقترح في وثيقة المشروع، مع
توضيح مسؤوليات كل شخص وتحديد نقاط التعاون.

------------------------------------------------------------------------

## Backend 1 --- Infrastructure, Identity, Delivery & Returns

**المسؤولية:** تأسيس أجزاء البنية الأساسية وإدارة الوصول، بالإضافة إلى
التوصيل والمرتجعات.

### Features

1.  Project Skeleton & Environment
    -   إعداد مشروع Spring Boot.
    -   إعداد Docker Compose.
    -   تجهيز PostgreSQL وFlyway.
    -   إعداد هيكل المشروع والـ common configurations.
2.  Authentication
    -   Login / Logout / Refresh / Current User.
    -   Spring Security.
    -   حماية الـ Endpoints.
3.  Users & Roles
    -   CRUD للمستخدمين والأدوار.
    -   ربط المستخدمين بالأدوار.
    -   تطبيق الصلاحيات.
4.  Audit Trail
    -   تسجيل العمليات المهمة.
    -   إنشاء Audit APIs وعرض السجلات.
5.  Notifications
    -   إنشاء التنبيهات الداخلية.
    -   APIs لعرض التنبيهات وتحديث حالتها حسب التصميم.
6.  Fleet & Vehicles
    -   إدارة المركبات.
    -   السعة والحالة ورقم التسجيل.
7.  Delivery Plans & Stops
    -   إنشاء خطط التوصيل.
    -   ترتيب المحطات.
    -   تعيين المركبة والسائق.
    -   التحقق من السعة.
    -   Dispatch وتحديث حالة التسليم.
8.  Returns
    -   إنشاء المرتجعات وربطها بالبيع الأصلي.
    -   Inspection وDisposition.
    -   Restock للمنتجات المقبولة.
    -   التنسيق مع مسؤول Finance في Credit Notes.

### Dependencies

-   يحتاج إلى اتفاق مع Backend 2 على بيانات المخازن والمخزون.
-   يحتاج إلى اتفاق مع Backend 3 على Sales Orders.
-   يحتاج إلى اتفاق مع Backend 4 على Credit Notes والفواتير.
-   يتعاون مع Frontend على Auth Flow وصفحات Delivery وReturns.

------------------------------------------------------------------------

## Backend 2 --- Catalog, Procurement, Warehouses & Inventory

**المسؤولية:** كل ما يتعلق بالمنتجات والموردين والمشتريات والمخازن
والمخزون.

### Features

1.  Catalog
    -   Products.
    -   Categories.
    -   Units.
    -   SKU Validation.
2.  Supplier Management
    -   إنشاء وتعديل وعرض الموردين.
    -   بيانات التواصل.
    -   Purchase History.
3.  Purchase Orders
    -   إنشاء وتعديل وإرسال واعتماد وإلغاء أوامر الشراء.
    -   حساب الإجماليات.
    -   إدارة حالات PO.
4.  Goods Receiving
    -   تسجيل الاستلام.
    -   Partial Receipts.
    -   ترحيل الاستلام وتحديث المخزون.
5.  Warehouse Management
    -   إنشاء وتعديل المخازن.
    -   تفعيل وتعطيل المخازن.
    -   عرض المخزون لكل مخزن.
6.  Stock Ledger & Balances
    -   تسجيل الحركات.
    -   حساب الأرصدة.
    -   Stock Adjustments.
    -   Reconciliation.
7.  Stock Transfers
    -   إنشاء التحويلات.
    -   Dispatch / Receive.
    -   تحديث رصيد المصدر والوجهة.
8.  Reorder Levels & Low-Stock Alerts
    -   إعداد الحدود الدنيا.
    -   حساب التنبيهات.
    -   التكامل مع Notifications الخاصة بـ Backend 1.
9.  Demand Planning
    -   تحليل الطلب التاريخي.
    -   حساب المتوسطات.
    -   اقتراح كميات إعادة الشراء.
    -   إظهار الفترة وطريقة الحساب.
10. Inventory Analytics Queries
    -   تجهيز البيانات المطلوبة لمؤشرات المخزون.
    -   Stockout Frequency.
    -   Inventory Turnover.
    -   Forecast vs Actual عند وجود Demand Plan.

### Dependencies

-   يحتاج إلى Backend 1 في Authentication وNotifications.
-   يحتاج إلى Backend 3 في بيانات المنتجات والمخزون المطلوبة لطلبات
    البيع.
-   يحتاج إلى Backend 4 في Cost Data وProfitability.
-   يتعاون مع AI Developer لإرسال Demand Plan Data إلى خدمة AI.

------------------------------------------------------------------------

## Backend 3 --- Customers, Pricing, Sales & Credit

**المسؤولية:** دورة البيع من تسجيل العميل حتى تأكيد الطلب وتجهيزه للصرف.

### Features

1.  Customer Management
    -   CRUD للعملاء.
    -   بيانات التواصل والحالة.
    -   Account Summary.
    -   Sales Representative Assignment.
2.  Sales Representatives
    -   إدارة ربط المندوبين بالعملاء.
    -   تحديد العملاء الذين يستطيع المندوب التعامل معهم.
3.  Wholesale Pricing
    -   Price Lists.
    -   Price List Items.
    -   Customer-Specific Pricing.
    -   Pricing Quote.
    -   Price Override مع Audit.
4.  Sales Orders
    -   إنشاء الطلبات وتعديلها.
    -   إضافة المنتجات والكميات.
    -   تطبيق الخصومات.
    -   حساب الإجماليات.
    -   Confirm / Cancel.
5.  Credit Policy
    -   حساب Credit Exposure.
    -   فحص Credit Limit.
    -   التحذير أو منع الطلب حسب السياسة.
    -   Credit Override بالتعاون مع الصلاحيات.
6.  Fulfillment
    -   تحديد المخزن.
    -   التحقق من المخزون.
    -   Reservation عند تطبيقه.
    -   صرف الكميات.
    -   تحديث Stock Ledger بالتنسيق مع Backend 2.

### Dependencies

-   Backend 2 مسؤول عن بيانات المنتجات والمخزون، ويجب الاتفاق على طريقة
    التحقق والحجز والصرف.
-   Backend 1 مسؤول عن Authentication وRoles.
-   Backend 4 مسؤول عن Invoices وPayments، ويجب الاتفاق على توقيت إنشاء
    الفاتورة بعد البيع.
-   Frontend يحتاج منه APIs واضحة للـ Customers وPricing وOrders
    وCredit.

------------------------------------------------------------------------

## Backend 4 --- Finance, Profitability & What-If Engine

**المسؤولية:** الحسابات المالية وتحليل الربحية ومحرك السيناريوهات.

### Features

1.  Invoices
    -   إنشاء الفواتير.
    -   إصدارها وإلغاؤها وفق القواعد.
    -   حساب الإجماليات.
    -   Due Dates وOutstanding Balances.
2.  Payments
    -   تسجيل المدفوعات.
    -   التحقق من المبالغ.
    -   عرض سجل مدفوعات العميل.
3.  Payment Allocation
    -   توزيع الدفعات على الفواتير.
    -   دعم السداد الجزئي.
    -   تحديث الأرصدة.
4.  Receivables
    -   متابعة المديونيات.
    -   Overdue Invoices.
    -   Receivables Aging.
5.  Credit Notes Integration
    -   استقبال المرتجعات المعتمدة من Backend 1.
    -   تعديل المبلغ المستحق على الفاتورة.
6.  Profitability Analysis
    -   Revenue.
    -   Discounts.
    -   Cost of Goods Sold.
    -   Gross Profit.
    -   Gross Margin.
    -   Product / Order / Customer Profitability.
    -   توزيع تكاليف التوصيل والمرتجعات حسب الطريقة المعتمدة.
7.  What-If Scenario Engine
    -   إنشاء السيناريوهات.
    -   حفظ Inputs وAssumptions.
    -   تحميل Baseline Metrics.
    -   حساب نتائج السيناريوهات الستة.
    -   حفظ Formula Version وSnapshot Timestamp.
    -   عرض Absolute Delta وPercentage Delta.
    -   توفير Comparison APIs.
8.  AI Integration Contract
    -   الاتفاق مع AI Developer على JSON Request/Response.
    -   تجهيز البيانات المجمعة التي سترسل لخدمة AI.
    -   استدعاء خدمة AI من Spring Boot فقط.
    -   حفظ الشرح المرتبط بالسيناريو.

### Dependencies

-   يعتمد على بيانات Sales وCustomers وCredit من Backend 3.
-   يعتمد على Cost وInventory وDelivery Data من Backend 1 و2.
-   يتعاون مباشرة مع AI Developer في Scenario Explanation.
-   يجب أن تظل حسابات السيناريو داخل Spring Boot، والـ AI يشرح النتائج
    فقط.

------------------------------------------------------------------------

## Frontend Developer --- React Application

**المسؤولية:** بناء جميع شاشات النظام وربطها بالـ Backend APIs، وليس
مجرد تصميم Dashboard.

### 1. Application Foundation

-   React Project Setup.
-   Routing.
-   Shared Layout.
-   Sidebar / Navbar.
-   Tailwind CSS.
-   Shadcn/UI.
-   API Client.
-   Token Handling.
-   Route Guards.

### 2. Authentication Screens

-   Login.
-   Current User.
-   التعامل مع صلاحيات المستخدم في الواجهة.

### 3. Master Data Screens

-   Products.
-   Categories.
-   Units.
-   Suppliers.
-   Customers.
-   Warehouses.
-   Vehicles.
-   Users & Roles.

### 4. Purchasing Screens

-   Purchase Orders List.
-   Create/Edit Purchase Order.
-   Purchase Order Details.
-   Goods Receipts.
-   Partial Receiving.

### 5. Inventory Screens

-   Stock by Warehouse.
-   Stock Movements.
-   Stock Transfers.
-   Stock Adjustments.
-   Low-Stock Alerts.

### 6. Sales Screens

-   Price Lists.
-   Customer-Specific Prices.
-   Sales Orders.
-   Create Order.
-   Order Details.
-   Fulfillment.
-   Credit Warnings.

### 7. Finance Screens

-   Invoices.
-   Payments.
-   Payment Allocations.
-   Customer Balances.
-   Receivables Aging.

### 8. Delivery Screens

-   Delivery Plans.
-   Delivery Stops.
-   Vehicle Assignment.
-   Delivery Status.

### 9. Returns Screens

-   Return Requests.
-   Return Inspection.
-   Return Disposition.
-   Credit Adjustment Reference.

### 10. Planning & Intelligence Screens

-   Demand Planning.
-   Profitability Tables.
-   KPI Dashboard.
-   What-If Scenario Wizard.
-   Baseline vs Scenario Charts.
-   AI Explanation Card.

### 11. Shared UI Responsibilities

-   Forms and frontend validation.
-   Search / Filtering / Sorting.
-   Server-side Pagination.
-   Loading / Empty / Error / Success States.
-   Responsive Layout.
-   Charts using Recharts and Tremor.
-   UI Tests.

**قواعد التعاون:** - الـ Frontend يبدأ بـ Mock Data أثناء تجهيز الـ
APIs. - OpenAPI/Swagger هو المرجع الأساسي لعقد الربط. - الحسابات
المعتمدة تأتي من Backend، ولا يتم تكرار Business Calculations بشكل منفصل
في الواجهة. - المتصفح لا يتصل بـ Claude أو AI Service مباشرة؛ يستقبل
النتيجة من Backend.

------------------------------------------------------------------------

## AI Developer --- Python, FastAPI & Claude

**المسؤولية:** تطوير خدمة AI مستقلة تشرح البيانات والنتائج، ولا تنفذ
العمليات التجارية.

### 1. AI Service Setup

-   إنشاء مشروع Python.
-   إعداد FastAPI.
-   إعداد الاتصال بـ Claude API.
-   إعداد Environment Variables للأسرار.
-   إعداد Health Check Endpoint.
-   تجهيز Docker Service.

### 2. Explain Scenario

-   Endpoint: `POST /ai/explain-scenario`
-   استقبال Baseline وScenario Results وDeltas والافتراضات.
-   تجهيز Prompt يشرح النتائج.
-   إظهار العوامل المهمة والافتراضات التي تستحق المراجعة.
-   إعادة شرح واضح ومختصر باللغة المناسبة.

### 3. Summarize KPIs

-   Endpoint: `POST /ai/summarize-kpis`
-   استقبال KPIs مجمعة.
-   تلخيص أداء الشركة.
-   شرح أهم الارتفاعات والانخفاضات.
-   عدم اختراع أرقام أو استنتاجات لا تدعمها البيانات.

### 4. Demand Insights

-   Endpoint: `POST /ai/demand-insights`
-   استقبال Demand Plan والبيانات الملخصة.
-   شرح طريقة الحساب والفترة.
-   توضيح سبب اقتراح كمية إعادة الشراء.
-   توضيح حدود البيانات والافتراضات.

### 5. AI Guardrails

-   عدم إرسال بيانات شخصية للعملاء.
-   استقبال Aggregated Data فقط.
-   وضع Timeout للطلبات.
-   التعامل مع Claude Errors.
-   إرجاع Fallback واضح عند فشل الخدمة.
-   عدم السماح للـ AI بتعديل Operational Database.
-   عدم السماح للـ AI باعتماد قرارات أو تنفيذها.
-   وضع Label واضح: AI-generated explanation.

### 6. Testing & Evaluation

-   اختبار جودة الشروحات.
-   اختبار الحالات التي تكون فيها البيانات ناقصة.
-   اختبار Timeout وFallback.
-   اختبار أن AI لا يضيف أرقامًا غير موجودة.
-   اختبار الـ JSON Contract مع Backend.
-   التنسيق مع Frontend على شكل عرض الشرح وحالة عدم توفره.

------------------------------------------------------------------------

# الجزء الرابع: طريقة التعاون بين أعضاء الفريق

## 1. Backend ↔ Frontend

-   Backend يحدد الـ API Contract وينشره في Swagger/OpenAPI.
-   Frontend يبدأ بناء الشاشات باستخدام Mock Responses.
-   بعد اكتمال الـ API، يتم ربط الشاشة بالـ Endpoint الحقيقي.
-   أي تغيير في Request أو Response يجب الاتفاق عليه قبل الدمج.

## 2. Backend ↔ AI

-   Backend هو المسؤول عن استدعاء AI Service.
-   AI Service تستقبل أرقامًا وبيانات مجمعة فقط.
-   Backend وAI Developer يتفقان على JSON Schema.
-   Scenario Engine يحسب النتائج، وخدمة AI تشرحها.

## 3. Frontend ↔ AI

-   Frontend لا يستدعي Claude مباشرة.
-   Frontend يستقبل الشرح من Backend.
-   يجب عرض AI-generated label.
-   يجب توفير حالة Unavailable وزر Retry عند فشل الشرح.

## 4. جميع أعضاء الفريق

-   كل Backend Developer مسؤول عن Unit وIntegration Tests الخاصة
    بموديولاته.
-   مراجعة Pull Requests بين أعضاء Backend.
-   استخدام Git Branches منفصلة لكل Feature.
-   مشاركة Seed Data موحدة للتجربة.
-   Demo أسبوعي لمراجعة ما تم إنجازه.
-   توثيق الـ APIs والقرارات المشتركة.

------------------------------------------------------------------------

# الجزء الخامس: ترتيب التنفيذ المقترح

الأفضل عدم بدء كل الـ Features في نفس الوقت؛ لأن بعضها يعتمد على اكتمال
أجزاء أخرى.

  -----------------------------------------------------------------------
  المرحلة                             ما يتم تنفيذه
  ----------------------------------- -----------------------------------
  0                                   Repositories, Docker, PostgreSQL,
                                      Flyway, Swagger, UI Kit

  1                                   Login, Users, Roles, Base Layout

  2                                   Products, Categories, Units,
                                      Suppliers, Warehouses, Customers,
                                      Vehicles

  3                                   Purchase Orders, Goods Receiving,
                                      Stock Ledger, Stock Balances

  4                                   Stock Transfers, Reorder Levels,
                                      Low-Stock Alerts

  5                                   Price Lists, Sales Orders, Credit
                                      Checks

  6                                   Fulfillment, Invoices, Payments,
                                      Payment Allocation, Receivables

  7                                   Returns, Restock/Disposition,
                                      Credit Notes

  8                                   Delivery Plans, Stops, Vehicle
                                      Capacity, Delivery Status

  9                                   Audit Events, In-App Notifications

  10                                  KPI Dashboard, Profitability

  11                                  Demand Planning

  12                                  What-If Scenario Engine &
                                      Comparison

  13                                  AI Service, Explain Scenario, KPI
                                      Summary, Demand Insights

  14                                  Testing, Security Review, Seed
                                      Data, Backup/Restore, Demo &
                                      Documentation
  -----------------------------------------------------------------------

**ملاحظة:** يمكن تطوير الواجهات بالتوازي باستخدام Mock Data، لكن ربطها
النهائي يعتمد على جاهزية الـ APIs.

------------------------------------------------------------------------

# الجزء السادس: نقاط لازم الفريق يحسمها قبل التنفيذ

1.  هل تسجيل الدخول سيكون JWT أم Session Cookie؟ الوثيقة تعتبر القرار
    النهائي TBD.
2.  هل سيتم تنفيذ Stock Reservation فعلًا أم سيتم الاكتفاء بالتحقق من
    الكمية وقت الصرف؟
3.  ما الطريقة المعتمدة لحساب Cost of Goods Sold: Weighted Average Cost
    أم تقريب ثابت واضح؟
4.  ما سياسة Credit Exposure: هل تشمل الطلبات المؤكدة التي لم تصدر لها
    فواتير؟
5.  هل يتم السماح بالـ Backorders؟
6.  ما حالات Purchase Order وSales Order وDelivery وReturn النهائية؟
7.  ما قواعد السماح بزيادة الكمية المستلمة عن أمر الشراء؟
8.  كيف سيتم توزيع Delivery Costs وReturn Costs على المنتجات أو الطلبات؟
9.  ما شكل JSON Contract بين Spring Boot وFastAPI؟
10. ما السيناريوهات والبيانات التجريبية التي ستستخدم في Demo؟

------------------------------------------------------------------------

# حدود النسخة الأولى MVP

حتى لا يتوسع نطاق المشروع أكثر من قدرة الفريق، هذه الوظائف لا يجب
تقديمها على أنها موجودة في الـ MVP:

-   Manufacturing / Bill of Materials.
-   Retail POS.
-   E-commerce Marketplace.
-   Customer Self-Service Portal.
-   Supplier Portal.
-   Payroll.
-   Full General Ledger.
-   Tax / E-Invoicing Legal Certification.
-   Payment Gateway Processing.
-   Live GPS Tracking.
-   Advanced Automatic Route Optimization.
-   Machine Learning Demand Forecasting.

**الخلاصة:** التقسيم المقترح يعطي كل Backend Developer مجموعة Modules
مترابطة، ويجعل Frontend مسؤولًا عن تجربة النظام بالكامل، بينما AI
Developer يبني خدمة مستقلة تشرح نتائج النظام. أهم نقطة هي الاتفاق المبكر
على API Contracts، خصوصًا بين Inventory وSales، وبين Returns وFinance،
وبين Scenario Engine وAI Service.
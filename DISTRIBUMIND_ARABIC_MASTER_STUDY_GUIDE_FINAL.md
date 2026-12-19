# DistribuMind

دليل للطالب الذي سيشرح المشروع من أول حركة مخزون لحد قرار إداري مبني على البيانات. ابدأ بمثال التوزيع في الفصل الأول، ثم تتبّع معاملة واحدة من الشاشة إلى قاعدة البيانات. بعد ذلك استخدم الفصول الرياضية وأسئلة المناقشة لاختبار قدرتك على شرح السبب والنتيجة.

**مفتاح الدليل.** «متحقق» يعني أن هناك اختبارًا أو شاهد قبول محددًا، و«من الكود» يعني أن السلوك مقروء من التنفيذ، و«تجريبي» يشمل Mock OTP وMock AI، و«تاريخي» يصف نقصًا في سجلات العرض. Forecasting مؤجل وPhase D متوقف. أي تطوير مستقبلي مذكور كسيناريو نقاش. عند التعارض يُرجّح التنفيذ الحالي وتقرير القبول النهائي على لقطة أقدم. الأرقام التعليمية بالجنيه المصري EGP ما لم يُذكر غير ذلك.

## المحتويات

1. [فهم المشروع من الصفر](#ch01)
2. [أساسيات العمل والـERP](#ch02)
3. [جولة الموقع والشاشات](#ch03)
4. [مسارات العمل الكاملة](#ch04)
5. [الأدوار والصلاحيات والأمن](#ch05)
6. [معمارية النظام](#ch06)
7. [التقنيات والمكتبات](#ch07)
8. [بنية الشفرة وتتبع الطلب](#ch08)
9. [البرمجة الكائنية OOP](#ch09)
10. [مبادئ SOLID](#ch10)
11. [أنماط التصميم والمعمارية](#ch11)
12. [هندسة البرمجيات وSDLC](#ch12)
13. [مخططات UML](#ch13)
14. [قاعدة البيانات وسلامة البيانات](#ch14)
15. [رياضيات المخزون والتكلفة](#ch15)
16. [ذكاء الأعمال والذكاء المالي](#ch16)
17. [بحوث العمليات OR](#ch17)
18. [تحليل What-If](#ch18)
19. [مساعد الذكاء الاصطناعي](#ch19)
20. [الاختبارات وضمان الجودة](#ch20)
21. [تشغيل العرض والمناقشة العملية](#ch21)
22. [إحصاءات الشفرة](#ch22)
23. [بنك أسئلة المناقشة](#ch23)
24. [نص العرض الشفهي](#ch24)
25. [المراجعة النهائية والمعجم](#ch25)

**خريطة الأدلة.** [القبول النهائي](FINAL_ACADEMIC_ACCEPTANCE.md)، [الجرد التقني](ACADEMIC_TECHNICAL_INVENTORY.md)، [حزمة الأدلة](docs/academic-release/ACADEMIC_EVIDENCE_PACK.md)، [دليل العرض](DEMO_GUIDE.md)، [قواعد المرحلة الثالثة](DISTRIBUMIND_PHASE3_BUSINESS_REQUIREMENTS.md)، [الأدوار ومسارات العمل](DISTRIBUMIND_PHASE3_WORKFLOW_AND_RBAC.md)، [المعمارية](docs/PROJECT_CONTEXT.md/architecture/system-architecture.md)، [RBAC](docs/PROJECT_CONTEXT.md/specs/03-rbac-matrix.md)، [تقدّم المرحلة E](docs/PHASE_3_0_E_CHECKPOINT.md)، [الفواتير](docs/PRINTABLE_SALES_INVOICES_CHECKPOINT.md)، [الذكاء المالي](docs/BI_FINANCIAL_INTELLIGENCE_CHECKPOINT.md)، [الذكاء الاصطناعي](docs/ADVANCED_AI_INTEGRATION_CHECKPOINT.md)، [الصياغة الرياضية](docs/OR_MATHEMATICAL_FORMULATION_CHECKPOINT.md).

<a id="ch01"></a>
## 1. فهم المشروع من الصفر

تخيّل شركة جملة في القاهرة تشتري كراتين منظفات من المورد، تخزنها في القاهرة أو الجيزة، وتبيعها لمحلات بخصم وبأجل. المحل طلب 80 قطعة بسعر 20 جنيهًا. موظف المبيعات عايز يعرف هل المخزون المتاح يكفي. المخزن عايز يعرف قد إيه اتحجز وقد إيه خرج. المالية محتاجة تعرف إمتى يحق إصدار الفاتورة، وهل الـ1,200 اللي وصلوا من العميل سددوا فاتورته كلها ولا جزء منهم سيظل متاحًا للتخصيص. الإدارة في آخر الشهر تسأل عن قيمة المبيعات وتكلفة البضاعة، ولو قدامها ثلاثة مخازن تسأل عن أقل خطة تكلفة لتلبية الطلب.

**ERP** اختصار Enterprise Resource Planning، وهو نظام يربط عمليات وأرصدة أقسام الشركة في نموذج أعمال واحد. الملف المشترك ممكن يجمع صفوفًا، لكن مع عمليتين متزامنتين، كل موظف قد يرى آخر 40 وحدة ويحجزها بالكامل. النظام يربط الحجز بكمية متاحة داخل معاملة، ويمنع تكرار أثر حركة مسجلة ويحتفظ بالمُنفِّذ والوقت. مفتاح الفرق عن CRUD، أي إنشاء وقراءة وتعديل وحذف، هو **القواعد العابرة للشاشات**. تأكيد الطلب يحجز، والإرسال يخصم ويُثبِت حركة، وإثبات التسليم يفتح باب الفوترة لكمية مؤهلة، وتخصيص الدفعة يسدد فاتورة بعينها.

| المجال | معناه من الصفر | الجزء الفعلي في DistribuMind |
|---|---|---|
| ERP | ربط الموارد والمستندات بين الأقسام | شراء ومخزون وبيع وتوصيل وتسوية تشغيلية |
| CRM | تنظيم علاقات وبيانات العملاء | سجل عملاء وتسعير وائتمان ومعاملات مرتبطة. إدارة حملات ومراحل فرص المبيعات خارج نطاق الدليل |
| WMS | إدارة عمل المخزن | أرصدة وحجوزات وحركات وتحويلات ومراحل تجهيز |
| TMS | إدارة حركة النقل | خطط ومركبات وسائق وسعة وإرسال وإثبات تسليم. مسارات القيادة الفعلية خارج نطاق نماذج التكلفة |
| BI | Business Intelligence، قراءة ما حصل عبر مؤشرات ونطاق زمني | المبيعات والشراء والمخزون والتوصيل والذمم ومساهمة التكاليف المغطاة |
| DSS | Decision Support System، اختبار البدائل قبل التنفيذ | OR وWhat-If يدعمان الاختيار ولا يرحّلان طلبًا أو حركة |
| Decision Intelligence | استخدام القياس والنمذجة والتفسير في دورة قرار | المدير يقرأ BI، يبني سؤالًا، يقارن OR أو What-If ثم يراجع شرح AI. التنفيذ التشغيلي له إجراء مستقل |

الموظف التشغيلي مسؤول عن وثيقة وحركة محددة. المدير يختار مثلًا سياسة توزيع أو خصم بعد مقارنة شروطها ونتيجتها. صاحب العمل يهمه استمرارية الرصيد والأثر المالي. المشتريات والمخازن والمبيعات والمالية والسائق لكل منهم مسؤولية مختلفة. قوة المشروع هي إمكانية تفسير أثر الخطوات وربطه بمصدره. حدود العرض تشمل البيانات التاريخية ناقصة التوثيق في بعض السجلات، تجريبية OTP وAI في البيئة الأكاديمية، وتأجيل التنبؤ. مثال يناسب المناقشة: 50 قطعة مثبت تسليمها يمكن أن تظهر في فاتورة ألف جنيه بينما 30 قطعة ما زالت محجوزة؛ رقم الفاتورة ورقم المخزون يصفان حالتين مختلفتين لنفس الطلب.

<a id="ch02"></a>
## 2. أساسيات العمل والـERP

### 2.1 البيانات المرجعية

- **Product وSKU.** المنتج هو الصنف، وSKU كود تشغيلي يميّز الصنف المتداول. فئة مثل «منظفات» تساعد البحث والتحليل. وحدة القياس مثل قطعة أو كرتونة تعطي الكمية معنى؛ تحويل الكميات يحتاج قاعدة ووحدة متوافقتين، فلا تفترض أن عشر قطع تساوي عشر كراتين.
- **Supplier وCustomer.** المورد يبيع للشركة، والعميل يشتري منها. شروط الدفع تحدد متى يحين السداد. قائمة السعر تحدد سعرًا تجاريًا صالحًا حسب إعداداتها؛ سعر البيع يختلف عن تكلفة تقييم المخزون.
- **Warehouse.** موقع تحكم في الرصيد والصلاحيات. توفر 50 وحدة في الجيزة لا يعطي موظف القاهرة تلقائيًا الحق في حجزها أو نقلها. الـ**ledger** سجل حركات يفسّر كيف وصلنا إلى الرصيد، مثل قيد استلام أو خروج أو نقل.

### 2.2 من الشراء إلى المخزون

**Procurement** يشمل اختيار المورد وإنشاء أمر الشراء واعتماده ومتابعة وصوله. **Purchase Order** التزام شراء بكميات وأسعار وشروط؛ البضاعة ما زالت عند المورد. الموافقة المستقلة تربط المسؤولية بشخص آخر وتجعل المراجعة ذات قيمة. **Goods Receipt** مستند ما وصل بالفعل؛ التسجيل والترحيل يحولان الزيادة إلى مخزون وتكلفة. لو طلبنا 100 ووصل 20، الأثر الفعلي 20. الفكرة تصلح أيضًا للإجابة عن سؤال «ليه ما نزودش المخزون لحظة اعتماد الطلب؟».

**On-hand** الكمية تحت يد المخزن. **Reserved** الجزء المحجوز لطلبات مؤكدة. **Available** الباقي القابل للتصرف، أي تحت اليد − المحجوز. **In transit** عهدة خرجت من المصدر ولم يقفل استلامها في الوجهة. الثبات المهم هنا هو أن النقل الداخلي ينقل الكمية والقيمة عبر عهدة، ثم يقفلها في المسار الطبيعي. متابعة In transit تحمي من عدّ العهدة مرتين أو نسيان الجزء الذي لم يصل.

### 2.3 من البيع إلى التحصيل

**Sales Order** يحدد ما وعدنا العميل بتوريده. التأكيد يختبر المخزون والائتمان قبل تثبيت الحجز. **Picking** جمع الصنف، و**Packing** تغليفه، و**Dispatch** خروجه لعهدة الشحن، و**Fulfilment** تنفيذ الكمية المراد تسليمها. خصم المخزون في المسار المقبول يتم عند Dispatch لأن البضاعة خرجت فعليًا، وليس أثناء التعبئة. **Proof of Delivery** دليل إتمام التسليم ويمنح أحقية الفوترة للكمية المؤهلة. خطة التوصيل تنسق المستندات والسائق والمركبة، وتفحص قيود السعة للوزن والحجم عندما تنطبق.

**Invoice** مطالبة بالسداد تُستَمد من التسليم المؤهل. **Due date** تاريخ الاستحقاق. **Receivable** مبلغ على العميل بعد التسويات. الحد الائتماني ضابط قبل الالتزام ببيع جديد حسب الرصيد والانكشاف؛ يوم التأخير يُقرأ بالنسبة لتاريخ الاستحقاق. **Payment** إثبات قبض، و**Allocation** تحديد الفاتورة التي سُددت به. لو قبضت 1,200 وخصصت 1,000، فهناك 200 **Unapplied Cash**. الزيادة لا تُحسب مرتين كقبض جديد أو كإيراد.

**Sales Return** يراجع سبب وكمية ما عاد. الفحص يحدد الصالح لاستعادة المخزون ضمن الأهلية. **Credit Note** إثبات ائتمان مرتبط بأصل الاستحقاق. قد يُطبق جزء منه على الذمم وقد يبقى **Available Customer Credit**. الفرق مع النقد غير المخصص أن مصدر الائتمان تخفيض مطالبة البائع، ومصدر النقد دفعة وصلت. استعادة الصالح تستخدم تكلفة الخروج الأصلية عندما يكون الرابط المؤهل موجودًا. مراجعة مستقلة وسجل **Audit** يحددان من أنشأ ومن اعتمد وما الذي تغيّر.

| الخلط الشائع | الفصل بين المعنيين |
|---|---|
| التأكيد والخصم | الحجز يحمي المتاح، والخصم عند الإرسال يغيّر تحت اليد |
| القبض والإيراد | الأول سيولة، والثاني قيمة بيع ضمن نطاق وتاريخ محددين |
| السداد والائتمان | تخصيص المال يقلل المستحق، والائتمان قد يظل متاحًا بعد تحصيل الفاتورة |
| مساهمة وربح | المساهمة المسجلة تخص مجموعة تكلفتها مغطاة. صافي الربح يحتاج مصروفات ونطاقًا أوسع |

مصادر القراءة [متطلبات الأعمال](DISTRIBUMIND_PHASE3_BUSINESS_REQUIREMENTS.md) و[المسارات والأدوار](DISTRIBUMIND_PHASE3_WORKFLOW_AND_RBAC.md) و[القبول النهائي](FINAL_ACADEMIC_ACCEPTANCE.md).



<a id="ch03"></a>
## 3. جولة الموقع والشاشات

افتح المسارات من القائمة الجانبية بعد تسجيل الدخول. أزرار الشاشة تتغير حسب الدور وحالة المستند. التحكم النهائي في الخادم وداخل الخدمة. الجدول يذكر مسارات REST النسبية إلى `/api/v1` إلا حين يبدأ المسار بـ`/auth`. عناوين الحزم في عمود Java هي أسماء يمكن البحث عنها تحت `Backend/src/main/java/com/distribumind/modules`. الشاشات متعددة الاستخدام في `ModulePage.jsx` تختار إعداداتها حسب `moduleKey`، لذلك «فتح التفاصيل» قد يظهر في الصفحة نفسها.

### 3.1 الدخول وحسابات المستخدمين والبيانات المرجعية

| الشاشة والأدوار | ماذا أستخدم وما النتيجة؟ | مسار التنفيذ، التحقق، وسؤال المناقشة |
|---|---|---|
| Welcome `/welcome` و`/` للزائر | اقرأ التعريف واضغط Login أو Register. الجلسة القائمة تعيد توجيه المستخدم للداخل | `PublicPages.jsx` و`App.jsx`. شاشة تقديم وتنقل، بلا سجل قاعدة بيانات. سؤال «هل رابط Dashboard يعطي صلاحية؟» الصلاحية من الخادم |
| Login `/login`، Register `/register` | أدخل البريد واطلب رمزًا. التسجيل يستخدم التحقق ثم بيانات الحساب، ثم انتظار تفعيله. الخطأ في الرمز أو الحساب غير النشط يمنع إصدار جلسة | `Passwordless.jsx → /auth/otp/{mode,request,login,verify-registration,register} → PasswordlessController`. `UserRepository` للحساب والبيانات الدائمة، ومسار الحالة والموافقة في `UserManagementService` |
| Dashboard `/` للأدوار المصرّح لها بالـworkspace | البطاقات مثل الأصناف والعملاء النشطين وأوامر الشراء المفتوحة والمخزون المنخفض، والرسوم التشغيلية. جرّب مقارنة بطاقة بالنطاق نفسه في المصدر قبل استنتاج اختلاف | `Dashboard.jsx` و`dashboardRequests.js → /analytics/workspace` و`/analytics/dashboard` و`/analytics/dashboard/summary` بحسب الدور. `DashboardController → DashboardService` يجمع بيانات مرجعية وتشغيلية. إعادة الدخول أو 403 تساعد في تفسير رفض الصلاحية |
| Products `/products` وProduct Details `/products/:id` | ابحث عن SKU، راجع الاسم والفئة والوحدة والحالة، وافتح التفاصيل ورصيد الصنف. أضف أو عدّل بالتصريح المناسب. الإيقاف يحفظ مرجع العمليات التاريخية | `ModulePage.jsx` و`StockHealthPage.jsx → /products` و`/products/{id}[/status]`. `CatalogController → CatalogService → ProductRepository`، والصنف يشير للفئة والوحدة. جرّب قراءة SKU قبل وبعد الانتقال للتفاصيل. السؤال «لماذا للكود وظيفة غير الاسم؟» الربط التشغيلي ثابت |
| Categories `/categories` وUnits `/products/units` | الفئات للتجميع والوحدات لمعنى العدد. راجع الاسم والحالة وعدّل الفئة أو أضف وحدة إن ظهر الإذن. صلاحية القراءة أوسع من التعديل | `ModulePage.jsx → /categories` و`/units`. `CatalogService` يستخدم `CategoryRepository` و`UnitRepository`. رمز مكرر أو مرجع غير صالح يُرفض. مثال فئة تنظيف ووحدة قطعة |
| Suppliers `/suppliers` | اعرض الكود والاسم وبيانات الاتصال والحالة، افتح التعديل وفق الإذن. اختر المورد بعد ذلك من PO | `SupplierController → SupplierService → SupplierRepository` تحت `/suppliers`. المورد مرجع أمر الشراء. خطأ التكرار يحمي الهوية؛ يمكن الاحتفاظ بالسجل وإيقاف المورد. متاح للتصفح للإدارة والمدير والمشتريات والمخزن والمالية حسب القائمة |
| Customers `/customers` | راجع كود العميل وبياناته وشروط الأجل وحد الائتمان. تغيير الحد إجراء محدد، وحالة الائتمان تفسّر سبب منع البيع | `CustomerController → CustomerService → CustomerRepository` و`CreditExposureController → CreditExposureService` تحت `/customers/{id}/credit-status`. العميل مرجع الطلبات والفواتير والدفعات. المدير والمبيعات والمالية والمشتريات والإدارة حسب قائمة القراءة؛ صلاحيات الكتابة أضيق |
| Warehouses `/warehouses` | اقرأ المخزن والحالة ثم `WarehouseAssignmentsDialog.jsx` للإدارة المعنية. تعيين الموظف والدور التشغيلي والمدير الأساسي ومراجعة حالة التشغيل يؤثر على العمليات الجديدة | `/warehouses/{id}/assignments` و`/primary-manager` و`/operational-status`؛ `WarehouseOrganizationController → WarehouseOrganizationService` و`WarehouseController → WarehouseService → WarehouseRepository`. جرّب مقارنة مخزن مع قائمة `/warehouses/assigned`. 404 قد يخفي موردًا خارج نطاقك |
| Users وRoles `/users` و`/roles` لـAdmin وSuper Admin بالقائمة | راجع طلبات التفعيل والحالة والدور. وسائل تفعيل أو تعطيل أو إلغاء الجلسات تمر بخادم الصلاحيات. بطاقة Roles مرجع لما يملك الموظف | `UserController → UserManagementService → UserRepository` و`RoleController → RoleRepository`. `PATCH /users/{id}/status` و`POST /users/{id}/revoke-sessions`. طلب صالح بصيغة JSON يمكن رفضه بسبب نطاق الإدارة. جرّب قراءة سجل دون تعديل في العرض |
| Price Lists `/price-lists` للمدير والمشتريات والمبيعات والمالية وSuper Admin بالقائمة | راجع القائمة وبنود الأصناف والأسعار، تاريخ السريان والحالة، وشاهد نتيجة عرض سعر. وجود سعر للصنف في قائمة لا يعني صلاحيته لكل عميل وتاريخ | `PricingPage.jsx → /price-lists/{id}/items` و`/pricing/quote`؛ `PricingController → PricingService → PriceListRepository`. اشرح الفرق بين سعر افتراضي وسعر قُيّد في سطر بيع |

### 3.2 عمليات الشراء والمخزون والبيع والتوصيل

| الشاشة | طريقة العرض والعناصر التي تهمك | الشفرة والبيانات والفشل المتوقع |
|---|---|---|
| Purchase Orders `/purchase-orders` | صفوف رقم الطلب والمورد والمخزن والحالة والكميات. افتح طلبًا وافحص بنوده، مرّ على Submit ثم مراجعة Approval من شخص مستقل، وراجع خطة الاستلام والتسويات والمراجعات المتاحة | `ModulePage` و`ProcurementDialog` و`ReceivingPlanDialog`. `PurchaseOrderController → PurchaseOrderService → PurchaseOrderRepository`، وخطط ومراجعات عبر `ReceivingPlanService` و`ReplacementCommitmentController`. المورد والبنود والمخزن مرجع للمستند. تضارب الحالة أو محاولة اعتماد العمل الشخصي يُرفض |
| Goods Receipts `/goods-receipts` | رقم PO، المخزن وموعد الاستلام والكميات المقبولة. استعرض المستند ثم Post كمخزن مخوّل. افحص التصحيح أو عهدة المرفوض إن ظهرت لشخص مسؤول | `GoodsReceiptController → GoodsReceiptService → GoodsReceiptRepository` و`ReceiptCorrectionController → ReceiptCorrectionService`، `ReceiptIntegrityDialog.jsx`. `POST /goods-receipts/{id}/post`. المطابقة مع PO والخطة تمنع زيادة غير مبررة؛ مجرد الحفظ ليس حركة مخزون |
| Inventory `/inventory` | رشّح بالمخزن والصنف، اعرض On-hand وReserved وAvailable والحركات. شاشة العمل تعرض فتح/تسويات/نقل حسب الإذن. افحص نوع حركة التحميل أو الخروج والمرجع | `InventoryPage.jsx → /inventory/{balances,movements,adjustments,openings}`. `InventoryController → InventoryService → InventoryBalanceRepository/StockMovementRepository`، ومراجعة التسوية والفتح في خدميهما. الرصيد والحركات مرتبطان بالصنف والمخزن. اشرح لماذا تقرير القراءة لا يعطي Sales صلاحية الحركات نفسها |
| Stock Health `/inventory/stock-health` | قارِن حالة المخزون وحد الطلب، وافتح تفاصيل الصنف من النتائج. جرّب حالة منخفض وصفر في مخزن واحد | `StockHealthPage.jsx → /inventory/stock-health` و`PlanningController` لمسارات `/reorder-levels` و`/alerts/low-stock`. قاعدة الحد وتاريخ الحركة مهمان قبل تفسير Low Stock |
| Warehouse Transfers داخل Inventory | المصدر والوجهة والسطور والكميات وحالة العهدة. افحص Dispatch ثم Receive وصلاحية المصدر عند الإرسال والوجهة عند الاستلام | `StockTransferController → StockTransferService → StockTransferRepository/TransferCustodyRepository` تحت `/inventory/transfers`. المصدر يجب أن يملك متاحًا. عند فتح سجل تاريخي `POSTED` اشرح الفرق عن الإغلاق `CLOSED` لعهدة المسار الحديث |
| Sales Orders `/sales-orders` | جدول العميل والمخزن والحالة، اختر البنود والسعر والخصم وشروط البيع ثم Confirm. راجع Credit status، طلب الاستثناء إذا أتاحته الحالة، وإغلاق المتبقي عند تحقق شروطه | `SalesOrdersPage.jsx → /sales-orders/{id}/confirm` و`/credit-exceptions` و`/close-remainder`. `SalesOrderService` و`SalesOrderReservationService` و`SalesOrderRepository`؛ الطلب يتصل بالحجز والعميل. نقص متاح أو ائتمان يوقف المعاملة |
| Fulfilment `/fulfilment` | نفس مكوّن البيع في وضع التنفيذ. جهّز الشحنة المحجوزة ثم Pack. انتقل لخطة التوصيل للـDispatch. افتح سجل التنفيذ والكميات المنشورة | `/sales-orders/{id}/shipments` و`/shipments/{shipmentId}/pack` ثم `DeliveryPlanService → ShipmentService → FulfilmentService → InventoryFacade`. `ShipmentRepository` و`FulfilmentRepository`. `/fulfil` قد يرجع 409 عمدًا عند محاولة إخراج جديدة خارجه |
| Deliveries `/deliveries` | Ready shipments، المستودع، اليوم، المركبة والسائق والتوقفات. Assign ثم Dispatch للمسؤول المؤهل، سجّل إثبات التسليم كسائق معيّن، ثم Complete | `DeliveryPlansPage.jsx → /delivery-plans/{id}/{assign,dispatch,complete}` و`PATCH /delivery-plans/{id}/stops/{stopId}`. `DeliveryPlanService → DeliveryPlanRepository`. السعة والتعيين والتسلسل شروط مستقلة. راجع حالة Stop بدل استنتاج التسليم من Dispatch |
| Vehicles `/vehicles` | اقرأ تعريف المركبة وسعتها ووحدتها وحالتها وعدّل للسلطة المناسبة. قارِن وزن/حجم شحنة بالقيم المقابلة في الخطة | `ModulePage.jsx → /vehicles`، `VehicleController → VehicleService → VehicleRepository`. السعة المدخلة شرط إرسال، و`kg` في What-If خاص بمؤشره |

### 3.3 الفواتير والقرارات والإشعارات

| الشاشة | عناصر UI ونتيجة عملية | التنفيذ وسؤال أو خطأ متوقع |
|---|---|---|
| Invoices `/invoices` | تصفية واختيار فاتورة، عرض الحالة والبنود والتواريخ ورقم المستند، افتح Invoice Preview ثم Print أو Download PDF. الإصدار والإلغاء والتصحيح إجراءات بأذون وحالات محددة | `BillingPage.jsx → /invoices/{id}` و`/document`، `BillingController → BillingService → BillingRepository`. `InvoicePreview.jsx` و`invoiceDefinition.js`. قالب A4 بعناوين جدول متكررة وEGP، من بيانات المستند ولقطته. جرّب `DM-INV-0002`. المبلغ المؤرشف له أولوية على أي تجميع UI. 409 متوقع قبل إثبات التسليم |
| Payments `/payments` | افتح دفعة العميل والمبلغ وطريقة/مرجع الدفع، وافحص تخصيصاتها ورصيدها. اختيار فاتورة مفتوحة وتخصيص مبلغ يغير المتبقي على الفاتورة والدفعة | `/payments/{id}/allocations` و`/customers/{id}/open-invoices` و`/credits`، `BillingService` مع `ReceivablesRepository`. جرّب قراءة قبض وتخصيص منفصلين. الخطأ عند تكرار مرجع محمي أو تجاوز المتاح |
| Returns `/returns` | اختَر فاتورة مؤهلة وبندًا وكمية، راجع Inspect وReceive وApprove حسب المرحلة والدور. استعرض الجزء الذي دخل المخزون والائتمان الناتج | `ReturnsPage.jsx → /returns/eligible-invoices` و`/returns/{id}/{inspect,receive,approve}`. `ReturnController → ReturnService → ReturnRepository` مع `ReturnBilling`. الكمية المؤهلة ومراجعة الحالة والتكلفة الأصلية حدود للعملية |
| Business Intelligence وFinancial Intelligence `/analytics/intelligence` | نطاق التاريخ والفلاتر المتاحة، تبويبات وتقارير بطاقات ورسوم وجداول. افتح حساب القيمة أو خصم السداد وراقب تنبيهات التغطية. في الفصل 16 معنى الأرقام | `IntelligencePage.jsx` و`Reports.jsx` و`FinancialCalculators.jsx → /analytics/intelligence` و`/value` و`/early-payment`. `IntelligenceController` يستخدم خدمات التحليل والاستعلام. نتيجة غير متاحة قد تكون نقص تاريخ لا خللًا |
| Profitability `/profitability` | قارن الفترات والفلاتر. اقرأ تكلفة الأجزاء المغطاة والمساهمة وفجوة السطور بدل محاولة جمع عمودين بنطاقين | `ProfitabilityPage.jsx → /analytics/profitability → ProfitabilityController → ProfitabilityService`. بيانات الفاتورة وسطورها والتكلفة والإرجاع. جرّب ديسمبر كما في الفصل 16 |
| What-If `/what-if` للمدير | اختيار نوع واسم وفترة Baseline وحقول خاصة بكل نوع. Save ثم Run، ثم عرض الفرضيات والنتائج. Explain يشرح نتيجة موجودة | `ScenariosPage.jsx → /scenarios/{id}/{run,explain}`. `ScenarioController → ScenarioService → ScenarioCalculator` و`ScenarioRepository/ScenarioResultRepository`. غياب مبيعات/استلام للخط الأساس يعطي تعارضًا لبعض النماذج |
| OR `/operations-research` للمدير والإدارة | اختَر النموذج، Load Demo، أضف صفوفًا وغيّر الحدود، اطلع على Mathematical Formulation ثم Solve وانظر إلى النتائج | `OptimizationPage.jsx → /optimization/solve → OptimizationController → OptimizationService`. نموذج transient في الذاكرة. استيراد بعض قيم المخزون قراءة لتهيئة السيناريو؛ الحل لا يوزع مخزونًا. الحقل الفارغ له أخطاء ظاهرة |
| AI Assistant `/assistant` للمدير والإدارة | محادثة، إرسال، قراءة الحالة، إعادة المحاولة عند الإخفاق، وإدارة قائمة المحادثات. جرّب سؤالًا بنطاق ديسمبر | `AssistantPage.jsx → /assistant/conversations/{id}/messages`. `AssistantService` والملكية و`AssistantQueries`، ثم `AiServiceClient`. ظهور تاريخ سابق مشروط بالصلاحية ونطاق البيانات. رفض سؤال عام لا يحتاج تخمينًا |
| Notifications `/notifications` للمستخدم، وNotification Management `/notification-management` للإدارة | اقرأ الإشعار وعدّاد غير المقروء وMark Read/Read All. صفحة المسؤول تراجع Preview للمستلمين ثم Send عند الحاجة | `NotificationsPage.jsx → /notifications/{id}/read` و`/unread-count` و`/read-all`، و`/notification-management/{preview,send}`. `NotificationService → NotificationRepository` و`NotificationDispatchService`. قراءة الإشعار تخص المستلم، وSend عملية كتابة |
| Audit Log `/audit-log` للإدارة والمدير في القائمة | اعرض وقت الحدث والفاعل ونوع الحدث والمرجع، ويمكن قراءة أثر الإرسال من دليل القبول. يستخدم في التحقيق وإثبات الاستقلالية | `ModulePage.jsx → /audit-events → AuditController → AuditService → AuditEventRepository`. السؤال «هل الحدث يساوي حركة رصيد؟» الحركة أثر مالي/كمي، والحدث أثر مساءلة |
| Demand Planning `/demand-planning` للمدير والمشتريات في القائمة | تعرض الصفحة حالة التطوير والحدود الأكاديمية، بينما حد الطلب وتنبيهات المخزون وظائف قائمة | `DemandForecastingDevelopment.jsx` و`PlanningController` فيهما سطح تاريخي للتخطيط، و`InventoryAnalyticsController` يسمي `forecast-vs-actual`. أسماء المسارات لا تثبت نموذج Forecasting إحصائيًا. العرض يقف عند حالة التأجيل |

**مشاهدة الفاتورة بالتفصيل.** من Invoices اختر الفاتورة ثم View ثم Preview printable invoice. الواجهة تأخذ Snapshot عبر `/invoices/{id}/document` وتستخدم PDFMake لمستند A4 واحد للـpreview والتنزيل والفتح للطباعة. يعرض Issuer وCustomer والرقم وIssue date وDue date وPayment terms، وبنود الوصف والكمية والوحدة وسعر الوحدة والخصم والمبلغ. قبل الخصم وإجمالي الخصم يظهران حين يتطابق توثيق السطور، وحين لا يتطابق يظل Invoice total المسجل ويظهر تنبيه. عنوان الجدول يتكرر عبر الصفحات. Navy `#142B49` وSteel `#315D87` والورق أبيض، والإنجليزية للقالب مع خط Amiri للحقول العربية. القبول وثق PDF متعدد الصفحات وحفظ لقطة الإصدار. القالب مرشح لمراجعة بصرية نهائية، وشعار الشركة المعتمد غير موجود في worktree حسب checkpoint؛ تهيئة `InvoiceIssuerBrand` تقبل بيانات الشركة وعملها الفني عند توفيره. تُقرأ حالة التسوية الحالية من Billing عند الفتح، بينما يبقى الوصف والكمية والسعر وقيمة الإصدار ثابتة. لا تستخدم القالب كشهادة فوترة ضريبية. [دليل الطباعة](docs/PRINTABLE_SALES_INVOICES_CHECKPOINT.md)، [تعريف PDF](Frontend/src/features/modules/invoice/invoiceDefinition.js)، [الهوية](Backend/src/main/java/com/distribumind/modules/finance/application/service/InvoiceIssuerBrand.java).

الأخطاء المشتركة بتتقرأ حسب السياق. 400 صيغة أو مدخل، 401 جلسة، 403 عدم إذن، 404 مرجع غائب أو مخفي، 409 تعارض أعمال مثل محاولة فوترة قبل الإثبات. جولة الشاشة الأفضل تبدأ بنطاق ودور ثم تُظهر إجراءً وترجع لحالة المستند. [تعريف المسارات](Frontend/src/app/App.jsx)، [القائمة](Frontend/src/app/Shell.jsx)، [عميل HTTP](Frontend/src/services/api.js)، [شواهد الفاتورة](docs/PRINTABLE_SALES_INVOICES_CHECKPOINT.md).



<a id="ch04"></a>
## 4. مسارات العمل الكاملة

### 4.1 Procure-to-Stock

Purchasing ينشئ PO ويوثّق الخطة ويرسل للموافقة. Manager مستقل يراجع المنشئ وحالة المستند قبل `approve`، ويعتمد revision للخطة عند الحاجة. Warehouse ذو التعيين المناسب ينشئ GR من الطلب ويرحّله. الترحيل يربط سطر GR بسطر PO وبالمخزن، ويحدّث المخزون ويثبت Ledger. الطلب قبل وصول أي شيء والرصيد قبله مستقلان. في `PurchaseOrderService.submit` الانتقال `DRAFT → SUBMITTED` يسجل طلب مراجعة، واعتماد شخص مختلف يغيّره إلى `APPROVED`. من شاهد القبول، الرصيد 100 بتكلفة 1,200 أصبح 120 بتكلفة 1,440 بعد قبول 20 × 12، والمتاح 120 والمحجوز صفر. إعادة ترحيل وثيقة أو كمية تجاوزت المصرح تُفحص عند حالة وعناصر الوثيقة، مع حماية الكتابة داخل معاملة.

```mermaid
flowchart LR
  P["Purchasing: PO + receiving plan"] --> M["Manager مستقل: approval"]
  M --> W["Warehouse: goods receipt"]
  W --> V{"مخزن مؤهل وكميات صالحة؟"}
  V -->|نعم| S["Post: stock balance + movement"]
  V -->|لا| R["رفض وترجع المعاملة"]
```

### 4.2 Order-to-Cash

Sales Rep أو Manager يحرر الطلب. Confirm يتحقق من شروط البيع والائتمان والمتاح ويحجز 80. Warehouse يجهّز 50 ثم Pack. Coordinator يرسل الخطة والسائق يثبت التسليم. Finance يصدر ويخصص القبض. قبل التأكيد 120/0/120، بعد التأكيد والتعبئة 120/80/40، بعد الإرسال 70/30/40، بالترتيب «تحت اليد/محجوز/متاح». تكلفة 600 خرجت فأصبح الرصيد 840. قبل إثبات التسليم الفوترة مرفوضة. بعد الإثبات 50 × 20 = 1,000. لو تجاوز العميل سياسة الائتمان، طلب الاستثناء ومراجعته المالية إجراء منفصل عن التأكيد. محجوز 30 يظل لطلبه؛ خصم 50 من تحت اليد والمحجوز معًا يترك المتاح ثابتًا.

```mermaid
flowchart LR
  S["Sales: Confirm"] --> R["Reserve 80"]
  R --> P["Warehouse: Pack 50"]
  P --> D["Coordinator: Dispatch 50"]
  D --> E["Driver: proof"]
  E --> I["Finance: issue 1,000"]
  I --> C["Allocate 1,000 of 1,200"]
```

### 4.3 Warehouse-to-Warehouse

Warehouse مؤهل للمصدر يختار الوجهة وبنود النقل. Dispatch يسعّر 10 وحدات من المصدر بتكلفة 120 ويضعها في العهدة. Warehouse مؤهل للوجهة يقر استلام الـ10، فتنتقل القيمة نفسها إلى رصيد الوجهة وتصبح العهدة صفرًا و`CLOSED` في التحقق. قبل/بعد على مستوى الشركة انتقال 10 و120 بين مواقع، مع فصل العهدة أثناء الطريق. فشل محتمل: كمية أعلى من المتاح، وجهة غير صالحة، أو موظف خارج نطاق المستودع. حركات متزاوجة وقواعد الحالة والمراجعات المختصة للمعالجات الاستثنائية تمنع الإغلاق غير المتسق. وجود `/commands/{action}` دليل على حالات إضافية؛ اقرأ الوثيقة قبل وصف إجراء استثنائي وكأنه بديل تلقائي للإرسال.

```mermaid
flowchart LR
  A["Source: available units"] -->|dispatch 10| B["In-transit 10 · EGP 120"]
  B -->|destination receives 10| C["Destination +10 · EGP +120"]
  C --> D["CLOSED · custody zero"]
```

### 4.4 Sales Return-to-Credit

Sales/Warehouse/Finance بحسب صلاحية الخطوة يراجعون الفاتورة الأصلية والمسموح بإرجاعه. Warehouse يسجّل الفحص والاستلام في الحالة المسموح بها، وFinance يعتمد وفق ضوابطها. في شاهد القبول 3 قطع صالحة ترجع من 70 إلى 73، من 40 إلى 43 متاحًا، ومن 840 إلى 876 قيمة دفترية. تكلفة 36 = 3 × تكلفة خروج 12، بينما Credit Note بقيمة بيع 60. الفاتورة أصلًا مسددة، إذًا الائتمان 60 متاح. الحارس يراجع كميات مؤهلة وحالة الإرجاع، وتكرار الترحيل ينبغي أن يمر من حارس المستند ومرجع الحركة.

```mermaid
flowchart LR
  F["Issued invoice and eligible line"] --> I["Warehouse: inspect"]
  I --> B["Physical return per workflow"]
  I --> K["Finance: approve credit"]
  B --> S["Restore known original cost when eligible"]
  K --> C["Apply against due or retain available"]
```

### 4.5 Registration-to-Activation

الزائر يثبت بريدًا في مسار OTP ثم يسجل حسابًا. حالة Pending Activation معناها لا جلسة ERP صالحة بعد. المسؤول المؤهل يراجع الحساب ومنحه دورًا ضمن قيده، ثم يفعّله. مدير أو موظف يحتاج تعيين مخزن مناسب بعد اختيار الدور حيث يطبق النطاق. مثال تعليمي: حساب واحد Pending يصبح Active بعد الموافقة ويحصل على مجموعة أدوار محددة؛ صفر عمليات مالية من التحويل. انتهاء الرمز والحساب غير النشط وحجب التفعيل الذاتي أمثلة على الرفض. كود التجربة ورسائل الحسابات المسجلة ليست دليلًا على إرسال إنتاجي.

```mermaid
flowchart LR
  A["Public signup"] --> V["OTP verification"]
  V --> P["Pending activation"]
  P --> M["Authorized administrator"]
  M --> A2["Active + assigned roles"]
  A2 --> L["New authenticated session"]
```

### 4.6 Delivery Planning-to-Proof

Coordinator يبدأ من Ready Shipments، يعيّن المركبة والسائق ويراجع بيانات الوزن والحجم لحظة الإرسال. مثال تعليمي، 50 عبوة × 2 kg تستهلك 100 kg من سعة 150 kg، وفحص الحجم له حد مستقل. Driver المعيّن يسجّل الإثبات على توقفه. Coordinator يكمل الخطة بعد التحقق. المسار المقبول `DeliveryPlanService.dispatch() → ShipmentService.dispatch() → FulfilmentService.dispatch()` يسجل Issue ثم حالة الإرسال. في القبول تكرار الطلب لم يزد عدد الحركات: عملية مخزون واحدة وحدث `SALES_FULFILMENT_POSTED` واحد. `FulfilmentService.post()` في API القديم يحجب إصدار حركة جديدة بـ409، ويدعم استرجاع التعامل المطابق بمفتاحه وفق التنفيذ. هذا يمنع الالتفاف على فحص المركبة والتعيين، ويشرح سبب 409 أمام اللجنة.

```mermaid
sequenceDiagram
  participant C as Coordinator
  participant D as DeliveryPlanService
  participant F as Shipment/Fulfilment
  participant W as Inventory
  participant R as Assigned Driver
  C->>D: Dispatch assigned plan
  D->>D: Validate plan, load and assignments
  D->>F: Dispatch packed shipment
  F->>W: Post one stock issue
  R->>D: Record delivery proof
  C->>D: Complete plan
```

### 4.7 Invoice-to-Payment Allocation

Finance يُنشئ/يصدر فاتورة من كميات مستوفية ثم يسجّل القبض ويربط التخصيص. EGP 1,200 قبض، 1,000 تخصيص لهذه الفاتورة، 200 غير مخصص. قبل التسوية الذمم 1,000؛ بعدها صفر لهذه الفاتورة. لو طلب موظفان تخصيص نفس الباقي في وقت واحد، حماية الصفوف وقيد الرصيد وحالة السجل ضمن خدمة التسوية تمنع أن يكون المبلغ نفسه متاحًا مرتين. شاهد القبول رفض الفاتورة المكررة. تسلسل التخصيص لا يعيد كتابة بيانات المستند الصادر؛ سجل التسوية يوضح تغير المستحق.

```mermaid
flowchart LR
  P["Proof-backed fulfilment"] --> I["Finance issues EGP 1,000"]
  R["Finance records EGP 1,200"] --> A["Allocate EGP 1,000"]
  I --> A
  A --> F["Invoice due 0"]
  A --> U["Unapplied EGP 200"]
```

### 4.8 دورة القرار

Manager يحدد الفترة والمخازن، ثم يقرأ BI. لو سؤال تكليف نقل 500 وحدة، يحسب OR تكلفة 3,100 مقابل Baseline 6,000، وفر 2,900. لو السؤال «هنصرف قد إيه لو زدنا مركبتين؟» يضع Manager فرضيات What-If. AI يشرح رقمًا له حقيقة مفوضة أو يعلن نقص البيانات. قبل التحليل وبعده لا تغيير في رصيد المخزون. حفظ سيناريو أو محادثة يكتب بيانات تعريف القرار. إن قرر المدير التنفيذ، فالإجراء التشغيلي ما زال يطبق الاعتماد ونطاق المستودع.

```mermaid
flowchart LR
  B["BI: measure"] --> Q["Manager defines decision"]
  Q --> O["OR: optimize under constraints"]
  Q --> W["What-If: calculate assumptions"]
  B --> A["AI: explain authorized facts"]
  O --> A
  W --> A
  A --> M["Human review + separate ERP action"]
```

راجع [جدول قبول المعاملة وحماية replay](FINAL_ACADEMIC_ACCEPTANCE.md) و[دليل العرض](DEMO_GUIDE.md).

<a id="ch05"></a>
## 5. الأدوار والصلاحيات والأمن

**Authentication** إثبات الهوية أو الجلسة. **Authorization** تقرير ما يحق لهذه الهوية فعله على مورد بعينه. **RBAC** يربط الإذن بالدور، ثم **Scope** يضيّق الإذن إلى المخزن أو المهمة أو مالك المحادثة. الموظف ممكن يشوف تبويبًا لكن يظل ممنوعًا من صف أو إجراء. `ROLE_` بادئة Spring للأدوار في الخدمة الأمنية، والأسماء أدناه رموز المجال التي تتحقق منها `hasRole`.

| الاسم الفعلي | مثال قراءة | مثال كتابة بالنطاق | حد ثابت أو مهم |
|---|---|---|---|
| `SUPER_ADMIN` | لوحة الإدارة وBI والفاتورة وAudit | إدارة مستخدمين حسب ضوابطها | إصدار الفواتير `FINANCE`، Dispatch `DELIVERY_COORDINATOR`، وهذا لا يتحول لإذن بمجرد لقب الإدارة العليا |
| `ADMIN` | Dashboard وAudit وAssistant وOR | كتالوج ومستخدمون ومستودعات ضمن الخادم | قراءة الفاتورة الموثّقة رفضت Admin عاديًا بـ403 |
| `MANAGER` | Dashboard وBI وProfitability وOR وWhat-If | اعتماد PO كمدير مستقل؛ تعديل قوائم سعر | `ScenarioController` يطلب `MANAGER`. التملك والنطاق في الخدمة يظلان شرطين حيث طُبقا |
| `PURCHASING` | الموردون والشراء والاستلام ضمن السياسة | إنشاء وتعديل وتقديم PO، إدارة بنود المورد وخطة الاستلام | اعتماد PO أو خطة يطلب Manager، وترحيل GR يطلب Warehouse |
| `WAREHOUSE` | قوائم ذات نطاق مخزني | إعداد/تغليف شحنة، ترحيل استلام، نقل حسب المصدر والوجهة | وصول مستخدم القاهرة لسجل خارج نطاقه أعطى 404 في القبول |
| `SALES_REP` | عملاء وبيع وفواتير مصرح بها | إنشاء/تأكيد طلب وطلب استثناء ائتمان | Review المالي وإصدار الفاتورة لهما شروط الدور المالي |
| `FINANCE` | BI وProfitability وInvoice وPayments | إصدار أو إلغاء فاتورة وتخصيص دفعة وائتمان، مراجعات مالية مؤهلة | الدليل والكمية والاستقلالية شروط تعليمية وتجارية فوق الدور |
| `DELIVERY_COORDINATOR` | خطط ومركبات وشحنات جاهزة | Assign/Dispatch/Complete وإدارة Vehicle | إثبات التوقف `DELIVERY` المعيّن |
| `DELIVERY` | خطط التوصيل التي تخصه | تعديل حالة/دليل التوقف لدوره وتعيينه | قراءة أو تعديل خطة شخص آخر يخضع للنطاق والملكية |

**الاستقلالية** معناها منشئ المعاملة لا يؤكد أهليتها بنفسه حيث يشترط الفصل بين العمل والمراجعة. الحساب متعدد الأدوار يظل هو الشخص نفسه في فحص المنشئ. التطبيق المنطقي للأمان يجمع `@PreAuthorize` مع شرط نشاط المستخدم وScope وشروط سجل الأعمال. وحالة 404 خارج النطاق تخفي وجود السجل بدل إعطاء المستخدم دليلًا عليه. في `IndependentApproval.approve` شرط `requester<>?` يمنع مقارنة الشخص بنفسه، و`payload=CAST(? AS jsonb)` يطلب مطابقة مادة المراجعة، وتُراجع صلاحية الدور والتعيين الحي. `Propagation.MANDATORY` يفترض أن الإجراء جزء من معاملة موجودة.

**JWT** توكن موقّع يحتوي claims مثل نوع التوكن ومعرّف المستخدم ومعرّف الجلسة. التوقيع يكشف التلاعب؛ محتواه ليس مخزن أسرار. `JwtAuthenticationFilter` يقرأ Bearer، يحلل access، ثم `loadActiveSession` يستعيد المستخدم والجلسة والأدوار الحالية. لذلك سحب الجلسة أو الدور يؤثر في إعادة فحص الطلب، و`/auth/refresh` يدوّر refresh token مستخدمًا مرجعًا مخزنًا كـhash. `/auth/logout` يسحب جلسة ويتبعها تنظيف العميل؛ `sessionStorage` في المتصفح يخزن الجلسة. مدد الانتهاء تضبطها التهيئة. BCrypt من Spring Security للتحقق من كلمات المرور في المسار الداعم، وOTP مسار مختلف، ومفاتيح الربط لا تُعرض في المستند. رجوع 401 عند غياب/بطلان المصادقة يحدث قبل منطق الفاتورة.

**Mock OTP** وضع تجربة صريح ببيئة Phase E preview وضوابط loopback والمنفذ وهوية DB ومسار PGDATA وإصدار PostgreSQL. رفض طلب يحمل علامة forwarding جزء من الحارس المتحقق. هدفه تسهيل عرض حسابات اصطناعية في البيئة المحلية. **CORS** سياسة وصول المتصفح بين origins، وSpring يرفض origin غير مسموح كما في القبول. حتى مع origin صحيح يبقى JWT والصلاحية وعناصر الأعمال واجبة. **Bean Validation** مثل `@Valid` تفحص شكل الحقول، والخدمة تفحص القرار التجاري. **Audit Log** يُربط بالأحداث لتتبع الفاعل. لا تعرض بريدًا حقيقيًا أو JWT أو OTP قائمًا أو متغيرات runtime في المناقشة.

[قائمة الواجهة](Frontend/src/app/Shell.jsx)، [RBAC](docs/PROJECT_CONTEXT.md/specs/03-rbac-matrix.md)، [مرحلة Phase E](docs/PHASE_3_0_E_CHECKPOINT.md)، [القبول الأمني](FINAL_ACADEMIC_ACCEPTANCE.md).



<a id="ch06"></a>
## 6. معمارية النظام

المتصفح **Client** يتولى الإدخال والعرض. الـ**Server** يعمل على الطلب ويتحقق من الجلسة والأدوار ويطبق القاعدة التجارية. **REST** أسلوب لتبادل الموارد بعناوين HTTP، و**JSON** تمثيل للحقول والأرقام والقوائم. `GET` قراءة، `POST` إنشاء أو أمر مقيد مثل `dispatch`، `PATCH` تعديل جزئي، `PUT` تحديث بعقد محدد، `DELETE` إزالة حيث يتيحها العقد، مثل معالجة محادثة. قد يرجع `200` نتيجة، `201` إنشاء أو `204` نجاح دون body. Error body يُعرض بشكل مفهوم بدل الاعتماد على كود HTTP وحده. OR قد يرجع نتيجة ذات `status` مثل `INFEASIBLE` في عقده؛ هذا وصف للمسألة الرياضية.

**Controller** يحدد العقد ويفوّض. **Service** ينفذ سياسة الأعمال. **Repository** يسترجع ويحفظ وينفذ الاستعلامات. **Entity** كائن ذو هوية يُربط بسجل JPA حيث ينطبق. **DTO** شكل البيانات المتبادلة، يحافظ على استقلال العقد عن الـEntity. **Facade** واجهة ملف عمل متماسكة بين وحدتين، مثل مخزون للبيع وإرجاع. **Dependency injection** تسليم كائنات متعاونة من الخارج، غالبًا من Spring عبر constructor. **Transaction** وحدة ذرية تتغير فيها عدة سجلات كأثر واحد. النواة ERP **modular monolith**، أي Java runtime وشبكة معاملات مشتركة بحدود وحدات. Python خدمة مستقلة وضيقة للتفسير وتكوين المزود. فصلها يقلل اتصال منطق ERP بتفاصيل SDK ويوفر عقدًا مستقلًا، وباقي الوحدات تشترك في التطبيق وقاعدة البيانات.

```mermaid
flowchart LR
  B["React browser · REST JSON"] --> E["Spring Security filter"]
  E --> C["Controllers · DTOs"]
  C --> S["ERP / analytics services"]
  S --> R["JPA and JDBC repositories"]
  R --> D[("PostgreSQL")]
  C --> O["OptimizationService · ojAlgo / EOQ"]
  S --> A["AiServiceClient · internal bearer"]
  A --> P["FastAPI · Mock or configured provider"]
```

```mermaid
flowchart TB
  subgraph Local["Windows academic demo · IPv4 loopback"]
    U["Browser"]
    F["Built UI · 15892"]
    J["Spring Boot jar · 18892"]
    D[("academic_demo · PostgreSQL 55492")]
    P["Uvicorn · Mock AI 18092"]
  end
  U --> F
  U --> J
  J --> D
  J --> P
```

```mermaid
sequenceDiagram
  participant B as OptimizationPage
  participant A as Spring API
  participant S as OptimizationService
  participant M as ojAlgo or EoqModel
  B->>B: Normalize setup and render formulation
  B->>A: POST /api/v1/optimization/solve
  A->>S: Validated scenario and authorization
  S->>M: Solve typed model
  M-->>S: Candidate or analytical result
  S-->>B: Status, values, metrics and baseline
  B->>B: Render result for the matching scenario
```

الواجهة في العرض من bundle إنتاجي محلي. الخادم والذكاء عند منافذ مختلفة في Loopback، والاتصال محلي HTTP. `START_DEMO.cmd` يختار build مسجلًا ويدير عمليات العرض، و`STOP_DEMO.cmd` يتحقق من ملكيتها. الشكل أعلاه يشرح deployment الفعلي الأكاديمي؛ HTTPS وتشغيل عام وأداء الإنتاج تتطلب أدلة أخرى. [المعمارية المكتوبة](docs/PROJECT_CONTEXT.md/architecture/system-architecture.md)، [دليل التشغيل](DEMO_GUIDE.md).

<a id="ch07"></a>
## 7. التقنيات والمكتبات

عمود «سبب الملاءمة» تفسير هندسي مبني على موضع الاستخدام. صيغة `^` نطاق manifest، ورقم PostgreSQL في الجرد نسخة بيئة موثقة، وJava 17 مستوى المشروع. نسخ Maven المدارة تُحل من parent ونسخ npm من lockfile؛ حدود Python في `requirements.txt`.

| التقنية والإصدار المدعوم بالدليل | الاستخدام والملاءمة | البديل وما سيصعب بدونه |
|---|---|---|
| Java 17 | الأنواع وBigDecimal وrecords وواجهات تجعل عقد المخزون وOR والمالية مقروءًا ويمكن فحصه وقت البناء | C#/.NET ممكن. ستحتاج إلى إعادة كتابة نماذج الأعمال ودمج الأمان وطبقة البيانات |
| JavaScript وJSX وHTML وCSS | ES modules لمنطق UI، وJSX يصف الشجرة، وHTML يعطي العناصر معنى، وCSS للطباعة والـworkspace | TypeScript محتمل لتحسين عقود UI، وSSR خيار تطبيقات أخرى. إعادة تنفيذ مزامنة الواجهة والطباعة يدويًا تزيد التكلفة |
| Python 3 | خدمة AI وأدوات التحقق، مفيد لتكامل SDK وتمرير نماذج صغيرة | FastAPI يمكن استبداله بخدمة JVM أو Node؛ اختيار اللغة لا يجعل النتائج المالية موثوقة بذاته |
| SQL / PostgreSQL 16.16 في الجرد / JDBC | معاملات وقيود واستعلامات تجميعية. JdbcTemplate في السيناريوهات والمالية، سائق PostgreSQL يصل Java بالخادم | MySQL أو SQL Server يحتاجان مراجعة SQL الخاص بـPostgres والأقفال والـmigrations؛ CSV يفتقد سلامة المعاملة |
| Spring Boot 3.4.2 وSpring Web | تجميع الإعدادات ومسارات MVC، `BillingController` يعرّف API JSON | Quarkus وMicronaut بدائل Java؛ التعامل اليدوي يتطلب routing وserialization وexception mapping |
| Spring Security وJJWT 0.12.6 وBCrypt | filter chain مع method security، JWT للتوقيع والـclaims، BCrypt لتجزئة كلمة المرور والتحقق منها | مزود OIDC مؤسسي مع Spring خيار مستقبلي، Argon2 بديل تجزئة وفق سياسة. تشفير كلمة المرور القابل للعكس خيار مختلف وأضعف كتصميم تحقق |
| Spring Data JPA وHibernate وHikariCP | JPA عقد mapping وHibernate تنفيذه، ومستودعات JpaRepository لبيانات مرجعية، وpool اتصالات يقلل فتح الاتصال لكل طلب | jOOQ أو JdbcTemplate لتصريح SQL. المشروع يمزج حسب نوع الاستعلام. الاعتماد الكلي على ORM يخفي بعض كلفة الاستعلامات |
| Bean Validation وSpring Actuator | `@Valid` يفحص عقد الطلب و`/actuator/health` يوضح صحة الخدمة | فحص DTO يدوي وأداة مراقبة خارجية؛ تحقق الشكل يحتاج دائمًا قواعد أعمال مستقلة |
| Flyway | SQL متسلسل قابل للتكرار عبر بيئات تبدأ من تاريخ معلوم، ويحفظ الإصدار والـchecksum | Liquibase؛ SQL يدوي وحده يصعب تتبع تاريخ الـschema |
| ojAlgo 55.2.0 | بناء LP/MILP من Java داخل ERP ومعالجة النتيجة بمدقق مستقل | OR-Tools أو solver خارجي؛ ستتغير حدود التنفيذ وعقد المعاملات وقد يلزم native runtime |
| springdoc OpenAPI 2.8.4 | وصف REST مع Swagger UI عند التهيئة المناسبة، مفيد لفهم الحقول من الـcontrollers | schema مكتوب يدويًا يفيد التعاقد لكنه يحتاج مزامنة مستقلة |
| React وReact DOM `^18.3.1`، Router `^6.28.0` | تركيب صفحات وحالة Draft وRoutes. `Shell` تخطيط و`OptimizationPage` حالة مسألة | Vue/Svelte بدائل؛ التعامل مع حالة وحفظ تزامن النتيجة يدويًا ممكن لكنه أكثر عملًا |
| Vite `^6.0.5`، Build موثق 6.4.6، npm | dev وتحزيم وproduction build؛ npm يشغّل lint وbuild وtest | webpack أو Parcel؛ تحتاج تهيئة وإدارة build موازية |
| Tailwind `^3.4.16`، PostCSS، Autoprefixer | موجودة بالـmanifest والتهيئة؛ CSS المشروع المخصص واضح في أوراق workspace والطباعة | CSS Modules أو design system مستقل؛ لا ننسب كل القالب لـTailwind |
| Recharts `^2.15.0` وLucide `^0.468.0` | مؤشرات مرئية، وأيقونات موحدة. قراءة المحاور والعنوان والفترة أهم من الشكل | ECharts أو D3 لتخصيص أكبر، وSVG يدوي يزيد العبء والصيانة |
| PDFMake 0.2.20 | تعريف مستند A4 من Snapshot وتحميل PDF من الواجهة، مع خط Amiri للأسماء العربية | توليد من headless Chrome أو خادم تقارير؛ يزيد تشغيل الخدمة أو تباين النسخ |
| FastAPI `>=0.115,<1.0` وPydantic `>=2.7,<3.0` وPydantic Settings `>=2.2,<3.0` | surface داخلي ونماذج request/response وقراءة الإعدادات بصورة مضبوطة | Flask مع تحقق منفصل أو Django. بدون schema يُصعب ضبط حقول السياق وأطوالها |
| Uvicorn `>=0.30,<1.0` وAnthropic SDK `>=0.40,<1.0` | الأول ASGI server، والثاني اتصال المزود المهيأ؛ Mock هو المقاس في العرض. سر المزود على خدمة Python | مزود آخر أو Mock deterministic. اختبار config لا يثبت اتصال حي |
| Maven وJUnit 5 وSpring Test | دورة بناء Java وإدارة الإصدارات وfixtures للتغطية، واختبارات Spring للتكامل | Gradle وTestNG خياران، والأوامر المتفرقة لا تضمن دورة بناء قابلة للإعادة |
| Testcontainers وChrome وNode test runner | DB اختبار معزولة عند توافر Docker، وبرامج تحقق End-to-End ولقطات، واختبار دوال الواجهة بـ`node --test` | DB اختبار محلية مضبوطة أو أدوات browser automation أخرى. اختبار DOM أو الدوال وحده لا يثبت تنزيل PDF أو الطباعة |
| ESLint وGit وGitHub | lint لقواعد JavaScript، Git لتاريخ وتتبع الفروق والفروع، وGitHub استضافة تعاون وفق سير المشروع | Mercurial مثال VCS. جودة المستودع والاختبار تقاس بأدلتهما؛ اسم GitHub لا يثبت مراجعة أو pipeline معينًا |

[Java manifest](Backend/pom.xml)، [Frontend manifest](Frontend/package.json)، [lockfile](Frontend/package-lock.json)، [Python requirements](AI-Service/requirements.txt)، [الجرد](ACADEMIC_TECHNICAL_INVENTORY.md).

<a id="ch08"></a>
## 8. بنية الشفرة وتتبع الطلب

```text
Backend/
  pom.xml
  src/main/java/com/distribumind/modules/<feature>/
  src/main/java/com/distribumind/shared/
  src/main/resources/db/migration/
  src/test/java/
Frontend/
  src/app/{App,Shell}.jsx
  src/features/{auth,modules,dashboard,intelligence,optimization,assistant,notifications}/
  src/services/{api,auth}.js
AI-Service/
  app/{main,config,security}.py
  app/{routers,schemas,services}/
verification/
  academic_priority/
  phase30a/
  phase30b/
  phase30c/
docs/
START_DEMO.cmd
STOP_DEMO.cmd
artifacts/academic-demo/
```

Modules كبيرة لها `presentation/application/domain/infrastructure` أو مجلد `api` لعقد العبور، و`optimization` و`assistant` يضمّان ملفات feature مباشرة. الـVite build ينتج ملفات عرض ولا يعدل منطق Java. الـPGDATA وبيانات التشغيل والـPIDs تحت artifacts وهي مستقلة عن ملفات المصدر. SQL المهاجرات `src/main/resources/db/migration` يؤسس schema، وSQL التحقق أو seed في `verification` له أغراض تشغيل واختبار منفصلة.

| رحلة نموذجية | المسار بعد `services/api.js`، ثم تخزين/نتيجة |
|---|---|
| Manager يفتح Dashboard | `GET /api/v1/analytics/workspace` وطلبات الملخص → DashboardController/Service → تجميعات DB → البطاقات والرسوم |
| زر تفاصيل SKU | StockHealthPage/ProductDetails → `GET /api/v1/products/{id}` → CatalogService/ProductRepository → `products` والروابط → التفاصيل؛ وحدات وفئات عبر نفس controller |
| فتح المورد/العميل | ModulePage → SupplierController/CustomerController → service وrepository المناظر → `suppliers/customers` → نموذج التفاصيل |
| تعيين مخزن وتفعيل حساب | WarehouseAssignmentsDialog عبر WarehouseOrganizationController؛ ModulePage عبر UserController → تحقق المسؤول وتعيين DB أو `users` و`user_roles` → الحالة الجديدة أو سبب الرفض |
| فتح سعر وConfirm | PricingPage → PricingController/PricingService/PriceListRepository → بيانات السعر؛ SalesOrdersPage → SalesOrderController/Service/Repository ثم InventoryFacade → حجز → Refresh |
| ضغط GR Post | ModulePage → GoodsReceiptController/GoodsReceiptService/GoodsReceiptRepository → GR ورصيد وحركة في المعاملة → حالة معتمدة للقراءة |
| Inventory transfer | InventoryPage → StockTransferController/Service/CustodyRepository → عهدة وحركات مع حالة قفل → أرقام المصدر/الوجهة |
| Pack ثم Dispatch | SalesOrdersPage ثم DeliveryPlansPage → Service التسليم مع Shipment وFulfilment؛ InventoryFacade يرحّل ثم DeliveryPlanRepository يعكس الحالة. Vehicle list من VehicleController/VehicleService/VehicleRepository |
| Preview وAllocation | BillingPage → BillingController/BillingService/BillingRepository أو ReceivablesRepository → مستند منتظم أو ذمة محدثة → InvoicePreview أو جدول الدفعات |
| فتح Return | ReturnsPage → ReturnController/Service/Repository → فاتورة وبند وإرجاع وتسوية مفوضة → عرض الحالة والأهلية |
| فتح intelligence وprofitability | IntelligencePage/ProfitabilityPage → controllers → `BusinessIntelligence` أو `ProfitabilityService` → تجميع JDBC → نتيجة مع scope وحدود التغطية |
| Run What-If | ScenariosPage → ScenarioController/ScenarioService/ScenarioCalculator → JDBC snapshot وScenarioResultRepository → جدول baseline/proposed/delta |
| Solve OR | OptimizationPage → OptimizationController/Service → EoqModel أو AllocationFormulation/LinearSolver → Result، بلا repository لحساب الحل |
| Send assistant | AssistantPage → AssistantController/Service → محادثة وقراءة facts مفوضة → FastAPI → تخزين النتيجة المفوضة → صياغة الرد |
| قراءة إشعار وAudit | NotificationsPage → NotificationController/Service/Repository → قراءة أو mark؛ ModulePage → AuditController/Service/Repository → جدول حدث |
| Demand Planning | Route إلى واجهة حالة التطوير وقراءة مصادر التخطيط المقبولة؛ تدفق Forecasting مؤجل |

**مقطع يربط HTTP بقواعد الخدمة.** في `GoodsReceiptController.java`:

```java
@PostMapping("/{id}/post") @PreAuthorize("hasRole('WAREHOUSE')") public GoodsReceiptResponse post(@PathVariable UUID id){return service.post(id);}
```

`@PostMapping` يحدد إجراءً على receipt محدد. `@PreAuthorize` يفحص الدور قبل تنفيذ الطريقة. `@PathVariable UUID` يفسر جزء العنوان ويرفض الشكل غير الصالح. `return service.post(id)` يفصل قانون المخزن والمعاملة عن HTTP؛ الـresponse يؤخذ من الخدمة ويتحوّل إلى JSON. وفي `OptimizationService`:

```java
if (scenario.type() == Type.EOQ) {
    require(scenario.baseline() == null, "Enter an EOQ baseline as an order quantity.");
    return EoqModel.solve(scenario.eoq());
}
```

الشرط يفرّع حسب عائلة النموذج، وشرط baseline يميز المدخل التحليلي عن خريطة تعيينات LP، ثم `return` يمنع EOQ من الدخول لمسار ojAlgo. فائدة فصل `Outcome` الخام و`Result` المعروض هي أن تحقق الجدوى يحدث قبل عرض النتيجة.

[GoodsReceiptController](Backend/src/main/java/com/distribumind/modules/procurement/presentation/controller/receiving/GoodsReceiptController.java)، [OptimizationService](Backend/src/main/java/com/distribumind/modules/optimization/OptimizationService.java)، [api.js](Frontend/src/services/api.js).



<a id="ch09"></a>
## 9. البرمجة الكائنية OOP

**Class** تعريف نوع، و**Object** نسخة لها حالة محددة في الذاكرة. تخيل كارت صنف ثابت الشكل ومكتوب فيه بيانات «صابون A»؛ كل كارت Object. **Field** قيمة مثل `sku` و**Method** عملية مثل `setStatus`. نفس صنف قاعدة البيانات يمكن أن يمثله object أثناء جلسة JPA؛ الهوية في DB أوسع من مكان الكائن في الذاكرة.

### 9.1 حالة وسلوك وهوية

من [Product.java](Backend/src/main/java/com/distribumind/modules/catalog/domain/model/Product.java#L113):

```java
public void setStatus(String status) {

    if (!"ACTIVE".equals(status)
            && !"INACTIVE".equals(status)) {

        throw new IllegalArgumentException(
                "Invalid product status"
        );
    }

    this.status = status;
}
```

`public` يتيح استدعاء العملية من الخارج، و`private` يقيّد الحقل نفسه داخل الـclass، و`protected` في constructor الفارغ يجعل عليه قيد وصول مفيد لـJPA. الشرط يحصر الحالة في قيم مسموحة والمقارنة تبدأ من String ثابتة لتتعامل مع null. `throw` يقطع التغيير لو المدخل باطل. `this` يشير للعنصر الجاري. **Encapsulation** تجمع الحالة وطريقة تعامل منضبطة. يستفيد المشروع من تطبيع الاسم والـSKU في `update` ورفض حالة غير معروفة؛ DB قيودٌ أخرى فوق ذلك. بعض حقول `User` لها setters مباشرة، فجزء من الضبط موجود في Service، ويقدر الطالب يذكر حدود التغليف من المثالين. سؤال «هل private وحدها كفاية؟» تعتمد القيمة على العمليات المتاحة ومن يتحقق منها.

من [User.java](Backend/src/main/java/com/distribumind/modules/auth/domain/model/User.java#L46):

```java
private Set<Role> roles = new HashSet<>();

protected User() {}

public User(String fullName, String email, String passwordHash) {
```

هذا **مقتطف جزئي** ينتهي عند رأس constructor ذي المعاملات. `Set<Role>` **Generics** تحصر عناصر المجموعة في Role وتمنع تكرار العناصر وفق المساواة. `new HashSet<>()` ينشئ الـCollection الفعلية لكل مستخدم. الـconstructor يبدأ تكوين Object. تعريف فارغ ومُعامل في النوع نفسه مثال overloading للـconstructors، ويختار Java التوقيع حسب الوسائط. `getRoles()` يرجع المجموعة في هذا النموذج؛ وجود getter لا يجعلها immutable. **Association** هنا ارتباط متعدد متعدد بين User وRole، ودور واحد ممكن يتعلق بأكثر من حساب. Product كذلك يرتبط بـCategory وUnit، ولا يملك دورة حياتهما. **Aggregation** صيغة UML ضعيفة لاحتواء عناصر مستقلة؛ يمكن تصور مجموعة منتجات في فئة تجميعيًا، وفي المخطط الذي يطابق JPA يكفي رسم association لعدم ادعاء ملكية دورة الحياة.

### 9.2 تجريد وعقد وتعدد أشكال

من [LinearSolver.java](Backend/src/main/java/com/distribumind/modules/optimization/LinearSolver.java#L8):

```java
interface LinearSolver {
    Outcome solve(LinearProblem problem);

    record Outcome(Status status, double objective, List<BigDecimal> values) {}
}
```

`interface` يكتب عقدًا يستطيع أي تنفيذ مؤهل الالتزام به. السؤال المنطقي «ما مدخلات الحل ومخرجاته؟» تجيب عنه `solve`. `Outcome` **record** يولّد component accessors وقيمة مساواة مناسبة للعقد. `List<BigDecimal>` مجموعة مرتبة للأرقام. الـrecord يمنع استبدال الحقول بعد البناء، لكن القائمة المرجعية قد تظل قابلة للتعديل إن لم تُنسخ دفاعيًا. **Abstraction** تجيب «ماذا يفعل؟» و**Encapsulation** تحمي «كيف نحفظ الحالة ونديرها؟». وجود `Solver` كواجهة لا يختلق abstract domain class؛ في `src/main/java` لم يظهر تعريف `abstract class` محلي في الجرد، بينما يورّث النظام أنواع Spring ويستخدم الواجهات.

من [OptimizationService.java](Backend/src/main/java/com/distribumind/modules/optimization/OptimizationService.java#L23):

```java
private final LinearSolver solver;

public OptimizationService() {
    this(new OjAlgoSolver());
}

OptimizationService(LinearSolver solver) {
    this.solver = solver;
}
```

`private final` يمنع إعادة تعيين dependency في service بعد البناء. `this(...)` يفوض تكوين الحالة لـconstructor آخر. `OjAlgoSolver implements LinearSolver` **interface realization**، وليس وراثة فئة. عند `solver.solve(problem)` يختار Java تنفيذ هذا الكائن فعليًا حسب نوعه وقت التشغيل. هذا **polymorphism** يسمح للاختبار أن يرجع candidate متحكمًا فيه. **Composition** هنا على مستوى كائنات الخدمة، لأنها تجمع مسؤوليات متعددة في كائن مركّب، وتعتمد على Solver؛ ملكية دورة حياته في UML يمكن أن تختلف بين default constructor وبين حقنه من الخارج. سؤال «هل إنشاء الحل الافتراضي في الداخل يلغي DIP؟» يحقق عزل استخدام العقد مع بقاء قرار الإنشاء داخل default constructor.

من [JwtAuthenticationFilter.java](Backend/src/main/java/com/distribumind/modules/auth/infrastructure/security/JwtAuthenticationFilter.java#L21) مقتطفان:

```java
public class JwtAuthenticationFilter extends OncePerRequestFilter {
```

```java
@Override
protected void doFilterInternal(HttpServletRequest request,
                                HttpServletResponse response,
                                FilterChain filterChain)
        throws ServletException, IOException {
```

`extends` **Inheritance** لفئة Spring. هذه الصفحة تعرض **Overriding**: Spring ينادي hook بتوقيع محدد وJava تشغل الكود المتخصص. `@Override` يطلب فحص توافق التوقيع من المترجم. `throws` يعلن الاستثناءات المفحوصة في عقد servlet. في body التوكن الفاسد يؤدي لمسح AuthenticationContext، ثم يكمل filter chain. هذا يخدم العمل بـfail closed على API المحمية. سؤال «فين overload؟» راجع constructors السابقة. «وفين override؟» `doFilterInternal`.

### 9.3 أنواع حالات واستثناءات وخدمات داخل المجال

من [InventoryValuation.java](Backend/src/main/java/com/distribumind/modules/inventory/application/service/InventoryValuation.java#L7):

```java
enum State { EMPTY, KNOWN, INCOMPLETE, PENDING_OPENING }

record Effect(BigDecimal quantity, BigDecimal knownValue, State state,
              BigDecimal carryingDelta, BigDecimal unitCost) {}

private InventoryValuation() {}
```

`enum` مجموعة حالات منتهية، فلا تتحول كتابة «knownn» إلى حالة جديدة. `Effect` يجمع أثرًا محددًا من الحساب ليسهل حفظه وفحصه. Constructor خاص لأن الفئة حاسبة static بلا حالة Object تشغيلية. `BigDecimal` اختيار لتحديد الدقة والـrounding، وقيمته immutable. في [ConflictException.java](Backend/src/main/java/com/distribumind/shared/exception/ConflictException.java) `super(message)` ينقل الرسالة إلى `RuntimeException`. **Exception handling** يوقف المسار الطبيعي عند تعارض مجال، وطبقة HTTP تختار status المناسب. rollback يتبع حدود المعاملة والإعدادات. مثال «حاول تعمل issue من رصيد تكلفته ناقصة»؛ العقد يرفض بدل إصدار تكلفة مفترضة.

**Dependency** علاقة استخدام. من [InventoryFacade.java](Backend/src/main/java/com/distribumind/modules/inventory/api/InventoryFacade.java)، `issueForFulfilment(...)` و`restockReturn(...)` يحددان ما يحتاجه البيع والإرجاع دون كشف تحديث أعمدة Ledger. `InventoryService implements InventoryFacade` يحقق العقد. [BillingService.java](Backend/src/main/java/com/distribumind/modules/finance/application/service/BillingService.java) فئة `@Transactional` و`implements ReturnBilling` وتمرر `SalesBilling` و`CurrentUserFacade` في constructor؛ أي تعتمد على تعاون من وحدات أخرى. الفصل بين Billing وReturn لا يُستنتج منه أن كل الطرق المالية قصيرة. سؤال المناقشة «إمتى أستخدم Association بدل inheritance؟» المستخدم **له** Roles؛ ليس نوع Role. خدمة Billing **تعتمد على** عقد SalesBilling؛ لا داعي لعلاقة is-a بين الخدمات.

<a id="ch10"></a>
## 10. مبادئ SOLID

| المبدأ | المعنى والمثال البسيط | دليل شفرة وتقييم داخل المشروع | تحسين وسؤال شفهي |
|---|---|---|---|
| S — Single Responsibility | سبب واحد متماسك للتغيير؛ تغيير تنسيق PDF لا ينبغي أن يغير عملية حجز المخزون | `InvoicePreview` يعرض الوثيقة، و`InventoryValuation.apply(...)` يحسب الأثر، و`post` ينسق الكتابة. `BillingService` لديه سياقات إصدار وتخصيص وتصحيحات كثيرة داخل حد مالي واحد | فصل العمليات المعقدة عندما تختلف أسباب التغيير. «أين أغيّر معادلة تكلفة؟» حاسبة التقييم، ثم اختبر الخدمات التابعة |
| O — Open/Closed | أضف تنفيذًا لعقد دون إعادة كتابة المستهلك | `OptimizationService(LinearSolver solver)` يسمح بتبديل Solver. زيادة نوع Scenario تعني تعديل enum وswitch والنموذج والمحرر | تسجيل handlers حسب النوع لاحقًا عند تزايد النماذج. «كل إضافة شفافة؟» تبديل Solver له seam، إضافة نموذج لها عقد UI/API |
| L — Liskov Substitution | من يستبدل تنفيذًا يجب أن يحترم المدخلات والنتائج والضمانات | `Outcome solve(LinearProblem problem)` عقد مشترك. `SolutionVerifier.verify(...)` يرفض حلولًا تخالف bounds أو القيود، ويقارن objective؛ `FEASIBLE` لها معنى أدنى من `OPTIMAL` | اختبارات Contract مشتركة لأي solver. «ماذا لو رجع objective صحيحًا مع متغير خطأ؟» فحص القيود يُطبَّق على التعيين |
| I — Interface Segregation | كل مستهلك يرى ما يحتاجه فقط | `LinearSolver` طريقة واحدة، `CurrentUserFacade` يفصل هوية المستخدم، و`ReturnBilling` عقد خاص بالإرجاع. `InventoryFacade` تجمع احتياجات حجز وإصدار واستعادة رصيد | عند تباعد العملاء قد split إلى stock reservation وposting ports. «هل واجهة كبيرة ميزة؟» تُقيم حسب احتياج مستهلكيها |
| D — Dependency Inversion | السياسة العليا تعتمد على عقد. DI وسيلة إعطاء التنفيذ والتجريد هو المبدأ | `private final LinearSolver solver;` و`private final SalesBilling sales;`. Billing ما زال يعتمد على repository ملموس وCustomerService، وdefault solver يُنشأ مباشرة | فكر في constructor binding مركزي عند الحاجة لبدائل. «هل كل constructor Injection يطبق DIP؟» وجود عقد مناسب هو الفارق |

صيغ الأسطر من [OptimizationService](Backend/src/main/java/com/distribumind/modules/optimization/OptimizationService.java)، [BillingService](Backend/src/main/java/com/distribumind/modules/finance/application/service/BillingService.java)، [SolutionVerifier](Backend/src/main/java/com/distribumind/modules/optimization/SolutionVerifier.java)، [InventoryValuation](Backend/src/main/java/com/distribumind/modules/inventory/application/service/InventoryValuation.java).

<a id="ch11"></a>
## 11. أنماط التصميم والمعمارية

النمط جواب متكرر لمشكلة. **GoF** اسم تصنيف لأنماط تصميم كائنية كلاسيكية. مشروعنا يجمع هذا مع أنماط معمارية وبيانات وآليات ضمان مختلفة.

| النمط أو الآلية | المشكلة والدليل | الفائدة والثمن أو البديل |
|---|---|---|
| Repository | `ProductRepository` و`BillingRepository` يعزلان SQL أو ORM عن واجهة HTTP | يسهل فهم أثر Service، وتظل الاستعلامات المركبة محتاجة تحسين؛ الوصول المباشر من Controller يخفي قاعدة الاختبار |
| Strategy-like وAdapter | `LinearSolver` يسمح باستبدال الحساب؛ `OjAlgoSolver` يحول النموذج إلى مفهوم مكتبة. `AiServiceClient` يكيّف عقد Java مع HTTP/Python | الاختبار يحقن بديلًا وAPI يتعامل مع نوع ثابت. محول جديد يحتاج ترجمة statuses وحدود |
| Facade | `InventoryFacade` يقدم حجز وإلغاء وإصدار وإرجاع، `CurrentUserFacade` يخفي تفاصيل نظام المصادقة عن مستهلك | يقلل عدد التبعيات المباشرة، ويحتاج عقدًا مركزًا |
| Dependency Injection | الاعتماد `final` يمر عبر constructor مثل `BillingService` | اختبارات بتعاون مختلف. الغموض يظهر مع قائمة dependencies طويلة |
| DTO وValue Object | `OptimizationModel` records لتبادل النتائج. `StockKey(warehouseId, productId)` مفتاح قيمي، والموديلات المالية سجلات قيم | استقرار العقد وتحكم في الحقول. record بقيمة List لا يوفر deep immutability تلقائيًا |
| MVC/API وLayered وModular Monolith | `BillingController` يستدعي Service في module، React يبني View، والنواة ERP خدمة واحدة | حدود مفهومة وسهولة الاتساق، مقابل نشر النواة معًا. خدمة AI منفصلة لنطاق محدد |
| State-machine-like | أوامر `submit` و`approve` و`dispatch` تفحص الحالة المشروعة ثم تنتقل | تمنع القفز على الموافقة. ليست هناك حاجة للادعاء باستخدام محرك State Machine خارجي |
| Snapshot | `/invoices/{id}/document` يخرج بيانات إصدار ثابتة وتقارير قد تفصح عن فجوة تاريخية. Scenario run يحفظ نسخة baseline | قابلية إعادة تفسير القرار. الاحتفاظ بالنسخ يزيد الشفرة اللازمة لدعم سجلات أقدم |
| Transaction script وIdempotency | Dispatch ينسق المخزون والتوثيق داخل معاملة. `reserveStock(command,line,...)` يربط تكرار العملية بهوية مقيدة | rollback يحجب الحالة الجزئية، وطلب مكرر لا يُحسب من جديد. المفتاح وحده يستلزم مقارنة السياق والحالة |
| Retry وCompensation | Assistant لديه `/messages/{requestId}/retry` وإعادة محاولة منضبطة. تصحيح الاستلام أو استعادة الإرجاع يضيف أثرًا يمكن مراجعته | Retry للتعطل المؤقت، وcompensation حركة عكسية لها causal trail. إعادة المحاولة العمياء على دفع قد تكرر أثرًا إذا انكسر العقد |

[الجرد التقني والأنماط](ACADEMIC_TECHNICAL_INVENTORY.md)، [الاعتماد المستقل](Backend/src/main/java/com/distribumind/shared/approval/IndependentApproval.java).

<a id="ch12"></a>
## 12. هندسة البرمجيات وSDLC

**SDLC** دورة حياة تطوير: المشكلة، المتطلبات، التصميم، التنفيذ، الاختبار، النشر والصيانة. في دراسة المشروع المشكلة اتساق إجراءات مشتركة بين أشخاص، والمتطلب **Functional** «فاتورة بعد دليل تسليم»، و**Non-functional** «أثر واحد في replay ونطاق Warehouse». **Feasibility** جدوى استخدام قاعدة موحدة ومكتبة OR خفيفة وAI تجريبي بدل تحميل الطالب مهمة بيانات وتدريب. **Traceability** تربط متطلبًا بعقد وخطوة تحقق. مراحل المشروع أدلة على تطوير تكراري؛ مناقشة Scrum تحتاج دليل مراسم وأدوار وجدولًا.

| أثر المتطلب | التصميم والتنفيذ | قبول وصيانة |
|---|---|---|
| الفصل بين الموظف والمعتمِد | `IndependentApproval` وأدوار وفحص الـactor | راجع Phase C وE وPO المستقل في آخر قبول |
| مالية يمكن تفسيرها | ledger تخصيص وSnapshot فاتورة ونطاقات BI صريحة | ديسمبر وفجوة السطور، إصلاح additive للائتمان بدل مسح التاريخ |
| قرار OR مفهوم | عقد typed وعرض mathematical formulation وتحقق مستقل | اختبارات النماذج وEGP 3,100 ولقطات الموبايل من checkpoint معتمد |
| عرض آمن وقابل للإعادة | demo معزول وMock OTP وحماية listener ownership | backup وrestore وrestart وfingerprints في القبول النهائي |
| شرح AI محدود ومفوض | عقد سياق صغير، Mock، مسؤولية Java عن DB | فحص authorization، preflight للمزود ونتائج الإنجليزية في القبول |
| تقنية قابلة للصيانة | boundaries وmigrations وفصل الأكواد عن artifacts | الاختبار الدقيق قبل تغيير مرحلة وتوثيق الديون التاريخية |

**Reliability** اتساق الاستجابة والبيانات عند التكرار والفشل. **Scalability** تحمل النمو مع كلفة مقبولة؛ limits وpool وسائل حماية أولية، ولا يوجد هنا benchmark إنتاجي موثق. **Usability** دور واضح وحالة وسبب رفض وpreview، مدعومة بشواهد Chrome في نطاقها. **Technical debt** تراكم التزامات مثل سجلات تاريخية لا تربط إثباتًا في توقيته أو قيمة Header بلا سطور مكافئة. إدارة التغيير أبقت snapshots والتاريخ وعرّفت الفجوة. إطلاق أكاديمي آمن أعطى أولوية لسلسلة تعمل ويمكن الدفاع عنها. Demand Forecasting مؤجل، وPhase D له حجوزات ترقيم مستقلة. [الأدلة الأكاديمية](docs/academic-release/ACADEMIC_EVIDENCE_PACK.md)، [متطلبات المرحلة الثالثة](DISTRIBUMIND_PHASE3_BUSINESS_REQUIREMENTS.md)، [القبول النهائي](FINAL_ACADEMIC_ACCEPTANCE.md).



<a id="ch13"></a>
## 13. مخططات UML

**UML** لغة لرسومات تصف السلوك والبنية. **Actor** دور خارجي يتفاعل مع النظام، و**Use case** هدف يمكن تحقيقه. `include` يعبر عن خطوة لازمة ضمن الحالة الموضحة، و`extend` إضافة اختيارية بشروط. Mermaid يقدم flowchart كتمثيل مفاهيمي لحالات الاستخدام.

```mermaid
flowchart LR
  S["Sales Rep"] --> C(["Confirm sales order"])
  C -.->|«include»| R(["Check and reserve stock"])
  E(["Request credit exception when needed"]) -.->|«extend»| C
  P["Purchasing"] --> O(["Submit PO"])
  M["Manager"] --> A(["Approve distinct actor's PO"])
  W["Warehouse"] --> G(["Post goods receipt"])
  D["Delivery Driver"] --> F(["Record assigned delivery proof"])
  N["Finance"] --> I(["Issue eligible invoice"])
  I -.->|«include»| V(["Verify delivery eligibility"])
```

**Class diagram** يكتب الحقول والعمليات، و`+` public و`-` private و`#` protected. **Multiplicity** مثل `0..*` تشرح عدد أبناء العلاقة. السهم المتقطع بمثلث يبين realization من التنفيذ إلى الواجهة، والمثلث المتصل generalization للوراثة. تركيب المنتج وفئته Association من عدة منتجات لفئة واحدة. Composition، الماسة الممتلئة، يلائم ملكية أمر الشراء لبنوده وظيفيًا؛ Aggregation، الماسة الفارغة، توصيف اختياري لعلاقة احتواء ضعيفة حين يكون لكل عنصر حياة مستقلة. حافظ على الفرق بين تبعية خدمة وإدارة دورة حياة سجل.

```mermaid
classDiagram
  class Product {
    -UUID id
    -String sku
    +setStatus(String status)
  }
  class Category
  class User {
    -String email
    -Set~Role~ roles
    #User()
  }
  class Role
  class PurchaseOrder
  class PurchaseOrderItem
  class LinearSolver {
    <<interface>>
    +solve(LinearProblem problem) Outcome
  }
  class OjAlgoSolver
  class OptimizationService
  class InventoryFacade {
    <<interface>>
  }
  class InventoryService
  class OncePerRequestFilter
  class JwtAuthenticationFilter
  Category "1" <-- "0..*" Product : category
  User "0..*" -- "0..*" Role : assigned
  PurchaseOrder "1" *-- "0..*" PurchaseOrderItem : lines
  LinearSolver <|.. OjAlgoSolver
  OptimizationService --> LinearSolver : depends on
  InventoryFacade <|.. InventoryService
  OncePerRequestFilter <|-- JwtAuthenticationFilter
```

**Sequence** ينظم الزمن رأسيًا؛ **lifeline** طرف خلال الطلب، والسهم رسالة. التسجيل يتبعه تفعيل، وهذا الرسم يركز طلبًا لاحقًا بعد التفعيل.

```mermaid
sequenceDiagram
  participant U as Browser
  participant P as PasswordlessController
  participant A as Auth and session services
  participant F as JwtAuthenticationFilter
  participant C as Business API
  U->>P: Validate sign-in code
  P->>A: Issue session for active user
  A-->>U: Access and refresh
  U->>F: Authenticated call
  F->>A: Verify active session and authorities
  F->>C: Continue chain
  C-->>U: Scoped response or HTTP error
```

**Activity** يدور حول خطوات ومعابر قرار. في الشراء قرر أولًا هل الموافقة مستقلة ثم هل الاستلام صالح.

```mermaid
flowchart TD
  S((Start)) --> Q["Submit PO"]
  Q --> V{"Approver authorized and independent?"}
  V -->|No| X["Reject"]
  V -->|Yes| R["Approve PO and receiving authority"]
  R --> C{"Actual quantities within authority?"}
  C -->|No| X
  C -->|Yes| P["Post receipt and inventory effect"]
  P --> E((End))
```

**State** يركز المستند: الأسهم التالية تخص مسارًا طبيعيًا مضغوطًا، والأسماء Business stages مفاهيمية حيث لا تطابق حرفيًا enum. التسليم والفوترة والقبض مستندات منفصلة.

```mermaid
stateDiagram-v2
  [*] --> Draft
  Draft --> Confirmed: validate and reserve
  Confirmed --> Packed: shipment prepared
  Packed --> Dispatched: plan issue posts
  Dispatched --> Delivered: assigned driver records proof
  Delivered --> Billed: Finance issues eligible quantity
  Billed --> Settled: active allocation covers due
```

**Component** يشرح حدود عقود المكوّنات، و**Deployment** يشرح أين تعمل. الرسم المحلي في الفصل 6 هو Deployment، وهنا Component مع تخصص القرار.

```mermaid
flowchart LR
  subgraph Java["Spring application"]
    F["Finance"]
    W["Inventory"]
    O["Optimization"]
    A["Assistant"]
    B["BI facts"]
    A --> B
    F -->|"SalesBilling / ReturnBilling contracts"| S["Sales / Returns"]
    S -->|"InventoryFacade"| W
  end
  A -->|"AiServiceClient"| P["FastAPI assistant"]
  O -->|"LinearSolver"| J["ojAlgo"]
```

```mermaid
sequenceDiagram
  participant R as React Assistant
  participant J as AssistantService
  participant D as Authorized ERP queries
  participant A as FastAPI
  R->>J: Message and request identity
  J->>D: Resolve intent and allowed data
  D-->>J: Bounded deterministic facts
  J->>A: Internal authenticated context
  A-->>J: Validated answer or failure
  J-->>R: Conversation message state
```

<a id="ch14"></a>
## 14. قاعدة البيانات وسلامة البيانات

**Relational database** جداول لها صفوف وأعمدة ذات أنواع. **PK** يميز الصف، و**FK** يضمن وجود المرجع في جدول آخر. **Unique** تمنع تكرار قيمة أو مجموعة، و**Index** يفيد القراءة أو يدعم قيدًا على حساب بعض كلفة الكتابة. **Join** يطابق عمودين مثل invoice_id لقراءة السطور. **Normalization** استخراج بيانات مشتركة بدل نسخها بلا حاجة. Snapshot فاتورة يكرر قيمًا مقصودًا لأنه ينتمي لزمن الإصدار.

| جداول أو سجلات | العلاقة والمعنى |
|---|---|
| `users` و`roles` و`user_roles` | رابط متعدد متعدد يحدد الأدوار، وجلسات refresh مرجعها المستخدم |
| `products` و`warehouses` و`stock_balances` | رصيد لوحدة تعريف صنف في مستودع، و`stock_movements` و`inventory_operations` للأثر والمرجع |
| `purchase_orders` و`purchase_order_items` و`goods_receipts` و`goods_receipt_items` | مورد له أوامر، والأمر له سطور واستلامات، وكل سطر استلام يرجع للبند المؤهل |
| `sales_orders` و`sales_order_items` و`fulfilment_items` | طلب العميل وسطره وتنفيذاته؛ رابط مخزون Fulfilment يحفظ أصل تكلفة الخروج |
| `invoices` و`invoice_items` | فاتورة العميل ومكوناتها التاريخية. Invoice snapshots في V46 تبقي اسمًا وهوية وعناصر إصدار ثابتة |
| `payments` وPayment Allocations والائتمان | الدفعة قد توزع على أكثر من فاتورة، والفاتورة لها عدة تسويات. credit ledger يربط credit notes بأصلها |
| `returns` وسطور الإرجاع وCredit Notes | ما عاد وأهلية الاستعادة والتسوية. بعض الروابط التاريخية ناقصة وتفصح عنها تقارير القبول |
| `delivery_plans` و`delivery_stops` | خطة لها توقفات وإثباتات بإسناد مركبة وسائق |
| transfer custody وaudit | عهدة نقل مؤقتة وآثار إغلاق، وسجل المراجعة يصف فعل مسؤول |

**ACID** في سيناريو 50 قطعة: Atomicity تعني كل الإرسال أو Rollback، Consistency تعني الحجز والباقي ملتزمان بالقيود، Isolation تمنع قراءة/تعديل مزدوج للصف في قرار متزامن بحسب أقفال الخدمة، Durability تعني بقاء الأثر بعد نجاح commit وإعادة التشغيل. `FOR UPDATE` في `BillingRepository` يقفل invoice أو payment أثناء التسوية، و`PESSIMISTIC_WRITE` في `PurchaseOrderRepository` و`GoodsReceiptRepository` و`StockTransferRepository` يمنع سباق الحالة. `InventoryFacade.lockStock` تتيح ترتيب تثبيت رصيد قبل قرار الحجز/الإصدار. الحماية في الطبقات (قيد وlock وحالة ومفتاح تنفيذ)، لا تستنتج أن كل جداول التطبيق تعمل بإعداد عزل Serializable.

**Flyway** يتحقق من تاريخ تطبيق SQL. هناك 42 migration من V1 إلى V39 ومن V44 إلى V46. V34 تقييم، V35 عهدة، V36 تعويض الاستلام والتسوية، V37 التزامات البيع، V38 تنفيذ الشحنة، V39 الذمم والإرجاع، V44 الحسابات، V45 الإشعارات والمخزون، V46 لقطة الفاتورة. V40–V43 محجوزة لـPhase D. **Backup** نسخة قابلة للتحقق، و**restore** إدخالها لقاعدة هدف معزولة. شاهد القبول استعاد نسخة إلى cluster disposable، واختبر عدم تكرار seed وcredit repair. البيانات التشغيلية خارج عرض الجامعة. [التصميم النصي](docs/PROJECT_CONTEXT.md/database/database-design-and-erd.md)، [الإصدارات](Backend/src/main/resources/db/migration)، [النسخ والاستعادة](FINAL_ACADEMIC_ACCEPTANCE.md).

<a id="ch15"></a>
## 15. رياضيات المخزون والتكلفة

| الرمز | المعنى |
|---|---|
| $Q$ | الكمية الفعلية للصنف في مخزن واحد |
| $R$ | الكمية المحجوزة من $Q$ |
| $A$ | المتاح $Q-R$ |
| $V$ | carrying value المعروف بالـEGP |
| $u$ | متوسط تكلفة الوحدة $V/Q$ عندما $Q>0$ والتقييم مكتمل |
| $q$ | كمية استلام أو إصدار موجبة في مثال المعادلة |

أولًا اقرأ الكمية. لو $Q=120,R=80$ إذًا $A=40$. عند dispatch $q=50$ من الحجز، $Q′=70,R′=30,A′=40$. **Out of stock** رصيد فعلي صفر، و**Fully reserved** رصيد فعلي قائم والمتاح مستنفد، و**Low stock** تعني أن المتاح الموجب أقل من أو يساوي حد إعادة الطلب في شروط الـView. مثلًا 8 متاح وحد 10 يستدعي المراجعة. `Unknown` له معنى عند نقص الدليل حسب View. حد إعادة الطلب تنبيه ومرجع قرار، والـEOQ في فصل OR حساب حجم طلب منفصل. Stock Health تتعامل مع حالة الرصيد وأهلية تشغيل المخزن، فلا تخلط مؤشرات العهدة مع المتاح للبيع.

**Perpetual WAC** يتحدث مع كل حركة متحققة. عند ورود $q$ بتكلفة $c$، $V′=V+qc$ و$Q′=Q+q$، فـ$u′=(V+qc)/(Q+q)$. مثال تعليمي مستقل، 100 بتكلفة 1,200 ثم 20 × 18 = 360، إذًا $V′=1,560$ و$u′=13$. لو أصدرت لاحقًا 50، $V_{issue}=1,560×50/120=650$ ويبقى 910. التحويل يأخذ من المصدر قيمة الإصدار ويحملها بالعهدة إلى الوجهة؛ لو الوجهة تبدأ بـ30 بقيمة 450 واستقبلت 10 بقيمة 120، تصبح 40 بقيمة 570 ومتوسط 14.25. عودة 3 من الإرسال ذي تكلفة 12 تسترجع 36 قيمة أصلية عندما يُعرف أثر الخروج. إعادة الصالح من الإرجاع تختلف عن قيمة credit note المتفاوض عليها.

من [InventoryValuation.java](Backend/src/main/java/com/distribumind/modules/inventory/application/service/InventoryValuation.java):

```java
BigDecimal issued = remaining.signum() == 0 ? knownValue
        : knownValue.multiply(delta.negate()).divide(quantity, 6, RoundingMode.HALF_UP);
return new Effect(remaining, knownValue.subtract(issued),
        remaining.signum() == 0 ? State.EMPTY : State.KNOWN,
        issued.negate(), unitCost(issued, delta.negate()));
```

`delta` سالبة للإصدار؛ negation يعطينا حجم الخروج الموجب. إذا صُرف الرصيد كله تُزال القيمة كلها حتى لا يتبقى فرق تقريب مع صفر وحدات. مقياس القيمة والتكلفة الداخلية 6 منازل `HALF_UP`، والكمية لها حدود DB/اختبارات مختلفة. عند استلام بلا قيمة مؤكدة يصبح تقييم الرصيد `INCOMPLETE` وتحتفظ الخدمة بالجزء المعلوم؛ إصدار يتطلب `KNOWN`. `PENDING_OPENING` يمنع حركة لرصيد قديم يحتاج opening معتمدًا. جزء من تعويض الاستلام يُحسب بالقيمة الأصلية وبنسبة كمية التعويض التراكمية، ولو عُكس كامل الأصل تُستخدم قيمته كاملة. بقاء جزء معروف من القيمة مع تكلفة ناقصة لا يجعل تكلفة الوحدات الناقصة صفرًا. [تقرير القبول](FINAL_ACADEMIC_ACCEPTANCE.md).



<a id="ch16"></a>
## 16. ذكاء الأعمال والذكاء المالي

### 16.1 أي وقت وأي مجموعة؟

`IntelligencePage.jsx` يبدأ بفترة تشمل 90 يومًا، و`Apply filters` يرسل From وThrough وWarehouse وProduct وCustomer الممكنين. يعرض Activity period وCurrent balances as of بتوقيت القاهرة. قلب المقارنة في المناقشة هو تثبيت التاريخ ونطاق المخازن والعملاء وتعريف numerator والـdenominator. `AbortController` وهوية الطلب يحددان أي response يخص الفلاتر الحالية.

| تبويب ومجموعة | قاعدة الحساب وما تعرضه |
|---|---|
| Business analytics، Sales performance | `Billed = Σ issued headers` بتاريخ الإصدار و`Net = billed − approved posted credits` بتاريخ قيد الائتمان. نمو المقارنة `(current − previous) / previous` إذا السابق موجب، والفترة السابقة بنفس عدد الأيام. رسم Net يومي وكميات فوترة قبل الإرجاع حسب وحدة الكتالوج الحالية. Ranking يعرض حتى 100 سطر، ويقسم الجزء الموجب على إجمالي Net المؤهل |
| Inventory | قيمة دفترية مسجلة، الجزء المعروف وعدد الأرصدة الناقصة، وكميات Physical/Reserved/Available حسب الوحدة. مخطط الحركة يعدّ سجلات وارد/صادر وليس صافي وحدات. Slow-moving يحتاج تاريخ 90 يومًا على الأقل ولا يوجد Sales Issue حديث. جدول تنبيه يعرض warehouse وSKU وحد الطلب والحالة |
| Procurement | قيمة الاستلام المقبول المرحّل بعد عكس التعويض المسجل؛ جدول Posted receipts يوميًا وصافي Accepted Value، Remaining Authority حسب الوحدة، والتزامات أوامر الشراء المفتوحة حسب المورد؛ المتبقي × تكلفة الوحدة في نطاق مؤهل. Commitment العام يظهر عند All warehouses |
| Delivery | Delivered وOn time وFailed وOutstanding حسب تاريخ الخطة ودليل التسليم المسجل. المنتج لا يفلتر Stops؛ نفس التوقف قد يشمل منتجات مختلفة |
| Profitability تبويب BI | `COGS` تكلفة البضاعة المباعة المرتبطة بحركة Fulfilment أو تكلفة مسجلة بديلة تاريخيًا. يعكس تكلفة إرجاع صالح معروف ويخفض صافي البيع بالائتمانات. `Gross contribution = eligible Net Sales − recognized COGS` وMargin = المساهمة/صافي البيع الموجب عند كفاية الدليل. الجدول اليومي وترتيب Product/Customer/Warehouse يصرحان بـUnknown cost entries |
| Profitability المستقلة | تنسب المساهمة إلى السطور التي لها مبلغ وتكلفة، وتفصح عن الفرق مع قيمة Header. التغطية تختلف حسب الفلاتر والربط، ولو ظهرت Cost of sales لسطور معينة فلا تسندها بمساهمة كل رأس فاتورة |
| Receivables & cash، Open AR | `Outstanding = eligible invoice amount − active payment allocations − applied credits`. Due date بالنسبة لـAs Of: Current إذا الفرق ≤ 0، ثم 1–30 و31–60 و61–90 و91+. Overdue ratio = overdue / outstanding عندما يصلح المقام؛ جدول Expected collection للأيام الثلاثين القادمة حسب الاستحقاق. التاريخ والنطاق يختلفان عن مبيعات الفترة |
| Credit position | Exposure = مستحق الفواتير + الالتزامات غير المفوترة بعد ما ينطبق من prepayments. Remaining line capacity = الحد − الانكشاف، ومعدل الاستخدام = الانكشاف / الحد الموجب. يظهر عند عميل واحد، وReview threshold مدخل مراجعة داخل الواجهة |
| Recorded customer receipts | إجمالي القبض بحسب Payment date، ثم تخصيصه الحالي والباقي غير المخصص، ونسبة التخصيص = allocated / received. لا تتم قسمة الدفعة على مخازن بلا قاعدة موثقة؛ اختر All warehouses. Unapplied ليس `Available Customer Credit` الناتج من Credit Note |
| Working capital | Inventory turnover وDIO يحتاجان تكلفة وأرصدة تاريخية قابلة للمقارنة؛ DSO يحتاج متوسط الذمم ومبيعات الأجل؛ DPO يحتاج ذمم المورد وتكلفة شراء متسقة؛ CCC نظريًا `DSO + DIO − DPO`. BI يصرح بعدم التوفر بدل اشتقاق هذه القيم من Snapshot واحد. وجود تقارير مخزون أخرى لا يثبت تلك النسب لهذه العينة |

**الـAPIs التاريخية للتخطيط والـInventory Analytics.** `inventoryTurnover` في هذا المسار يرجع `UNDEFINED` في التنفيذ القائم. `stockoutFrequency` يعدّ حركة صادرة أو تسوية/تحويلًا هابطًا إذا كان الرصيد المشتق موجبًا قبلها وصار عند أو تحت صفر، فهو رصد depletion proxy، لا عدد الطلبات التي ضاعت. `forecastVsActual` يسمي إجمالي `ISSUE_OUT` في الفترة السابقة المساوية Forecast proxy، ويقارنه بالإجمالي في الفترة المختارة؛ مثلًا 70 ثم 90 يعني فرق 20 في الـproxy. لا يُقدَّم كـDemand Forecasting المطوّر. [InventoryAnalyticsService](Backend/src/main/java/com/distribumind/modules/analytics/application/service/InventoryAnalyticsService.java).

### 16.2 التسوية النهائية

على بيانات العرض التاريخية 140,100 قيمة Invoice Headers. قبض 50,921 = 30,011 تخصيص + 20,910 غير مخصص. وافق النظام على ائتمان 529 = 366 بقي مطبّقًا + 163 بقي متاحًا، موزعًا 47 + 52 + 64. الذمم 140,100 − 30,011 − 366 = 109,723. القيمة الدفترية المعروفة للمخزون 1,841,985.75. اعتمد الإصلاح على قيود إضافية ومطابقة، مع الإبقاء على أرشيف الفواتير.

في 1–14 ديسمبر 2026 على مستوى الشركة، Dashboard وBI يقرآن **25,922** billed، وBI وAssistant بالإنجليزية يقرآن **25,631** net بعد 291 approved credits. في Profitability المستقلة **22,140** قيمة سطور مسجلة، فرق الـHeader **3,782** = 25,922 − 22,140، وتكلفة سطور **7,302**، والمساهمة **14,838** = 22,140 − 7,302، والنسبة **67.02%** = 14,838 ÷ 22,140. مقام آخر يجيب سؤالًا آخر. الفروق الستة `Header − Lines` هي +406 و+715 و−10 و+1,105 و+1,576 و−10، بالترتيب لفواتير `DM-INV-0014` و`0017` و`0018` و`0020` و`0023` و`0024`، ومجموعها 3,782. غياب تكلفة الأثر المتبقي يمنع التقرير على مستوى الشركة من إعلان Gross Contribution من هذه المجموعة. المصروفات التشغيلية غير داخلة في هذه المساهمة، والحسابات هنا تشغيلية أكاديمية. فواتير تاريخية 32 بدون دليل في وقته، 12 تسوية بتاريخ سابق لفاتورتها، بندا مرتجع بلا رابط أصلي. الحارس الحالي ثبت مستقلًا على restored copy.

### 16.3 القيمة الزمنية والخصم المبكر

وقت الحساب، Rate effective annual $r$ ككسر عشري و$t$ زمن بالسنوات. ACT/365F = الأيام الفعلية ÷ 365، وFractional يورد `years` مباشرة. `Basis NOMINAL/REAL` توصيف لاتساق مبالغ ومعدل يختارهما المستعمل، وليست خطوة استنتاج تضخم تلقائي.

| المعادلة | المثال وسبب الاستخدام |
|---|---|
| $PV=FV(1+r)^{-t}$ | 100,000 بعد نصف سنة عند 25% = 89,442.72 حاضرًا |
| $FV=PV(1+r)^t$ | 1,000 حاضرًا عند 10% لسنتين = 1,210، و`REQUIRED_COLLECTION` يستخدم نفس التحويل الأمامي لأنك تحدد ما يلزم في التاريخ المستقبلي |
| $NPV=\sum_i CF_i(1+r)^{-t_i}$ | نقديات موقعة: تكلفة −90,000 الآن وقبض 100,000 بعد نصف سنة، المجموع الاسمي +10,000 والقيمة الاقتصادية −557.28. `CONTRIBUTION` يطبق نفس جمع المقابل بحسب معنى المدخل |
| $PV_e=P(1-d)(1+r)^{-t_e}$ و$PV_n=P(1+r)^{-t_n}$ | المقارنة بنفس valuation date. فاتورة 125، خصم 20% الآن، أو 125 بعد سنة بمعدل 25%؛ القيمتان 100 |
| $d^*=1-(1+r)^{-\Delta t}$ | أقصى خصم تعادل في مثال معدل موجب؛ $\Delta t=t_n-t_e$، أي 20% في المثال |
| $r_{implied}=(1/(1-d))^{1/\Delta t}-1$ | تكلفة سنوية ضمنية للخصم من نسبة قبض Normal/Early؛ 25% في المثال. المجال العددي قد يجعل الناتج غير معروض |

`FinancialModels` يستخدم `BigDecimal` وMathContext 40 رقمًا، `rateLog` ثم `exp(log(1+r)×t)`، يحد المعدل بين −99 و500%، الزمن ≤50 سنة والمدخل النقدي ≤مليار. التقريب لقروش `HALF_UP` في العرض؛ الناتج الإجمالي محسوب من قيم قبل تقريب كل سطر. `value` يستخدم مدخلًا واحدًا لمسائل PV/FV/Required Collection وقائمة حتى 100 للـNPV/Contribution. `early-payment` يتطلب تاريخ سداد مبكرًا يسبق العادي. [واجهة التقارير](Frontend/src/features/intelligence/Reports.jsx)، [محرك التقارير](Backend/src/main/java/com/distribumind/modules/analytics/application/service/BusinessIntelligence.java)، [محرك الحساب المالي](Backend/src/main/java/com/distribumind/modules/finance/application/service/FinancialModels.java)، [تسوية القبول](FINAL_ACADEMIC_ACCEPTANCE.md).

<a id="ch17"></a>
## 17. بحوث العمليات OR

**Optimization** إيجاد أحسن قرار وفق معيار مكتوب. $x$ متغير قرار يحدد كمية، و$Z=\sum_j c_jx_j$ دالة هدف، و$c_j$ معامل تكلفة أو ربح. **Parameter** قيمة مدخلة، مثل الحد 200. **Constraint** يقيد الحل. **Feasible region** مجموعة كل الحلول التي تحقق القيود. **Optimal** أفضل عنصر feasible، و**infeasible** يعني لا عنصر يحققها، و**unbounded** يعني أن الهدف يقدر يتحسن بلا حد مع بقاء الجدوى. متغير Continuous يقبل الكسر، Integer يقبل الصحيح، وBinary حالة صحيح وحديه 0 و1. Continuous مع هدف وقيود خطية LP، كلها صحيحة ILP، ومزيجها MILP. Slack لحد علوي $b-a^Tx$، ولحد سفلي $a^Tx-b$. عند Equality تقيس residual عن الهدف. Utilization نسبة الاستخدام للسعة حيث معرّفة والسعة موجبة. Baseline تعيين مرجعي feasible؛ في minimize وفر = Baseline − Solution، وفي maximize تحسن = Solution − Baseline. قد تكون النسبة غير معرفة عند baseline صفري.

**واجهة مشتركة.** افتح Operations Research، اختَر نموذجًا، ظبّط `Quantity unit` (مثل units أو hours) و`Objective unit` (EGP في الأمثلة)، شغّل Compare when relevant، واكتب baseline على نفس الصفوف. `Load Demo` يملأ أرقامًا تعليمية قابلة للتعديل. `Scenario Setup` هو المدخل، `Mathematical Formulation` يعرض المعادلة الرمزية والعددية والحدود وتبديل الاتجاه والحالات، `Optimization Results` يعرض جواب API. أضف واحذف صفوفًا لترى الأعمدة أو المسارات تتغير. اكتب «0» إن كان المعامل صفرًا حقيقيًا، والفراغ يُعامل كـ`null` ثم يرفض الحقل المطلوب. قيم اختيارات الـbounds الفارغة قد تعني أن الحد اختياري. الواجهة تربط عرض أي تعيين مُحل بالمسألة المرسلة وتزيل stale substitution بعد التغيير. الصيغة dynamic preview، والحل الموثوق يأتي من الخادم.

### 17.1 Linear Programming

المسألة: نحتاج اختيار عدد Standard kits وPremium kits لتعظيم مساهمة مع ساعات تجميع وفتحات تغليف. واجهة `Variables` فيها Name وObjective coefficient وLower bound وUpper bound وDomain (continuous أو whole)، وBaseline إذا مفعل. `Constraints` فيها Name ومعامل لكل متغير وLower/Upper. حدان متساويان Equality. الحد السفلي بإشارة $\ge$، العلوي $\le$، والحدان يعرضان interval. `Objective direction` Maximization أو Minimization. يمكن إعطاء متغير binary باختيار whole وحدّين 0/1 حتى بدون زر باسم Binary.

- **الافتراضي.** Goal Maximize، $x,y\in\mathbb Z_{\ge0}$، المعاملان 30 و50، القيود $x+2y\le16$ و$x+y\le10$. الرأس المشترك $y=6,x=4$، والهدف 420. نقاط المحورين (10,0) 300 و(0,8) 400 والأصل صفر. بما أن رأس الـrelaxation صحيح، فهو أمثل كذلك للصحيح. Baseline (10,0) feasible ويعطي 300، تحسن 120. Constraint utilization للساعتين 16/16 و10/10، slack صفر.
- **مثال طالب.** Enter x,y whole بحد أدنى 0، objective 3,5 لــMaximize، قيود $x+y\le4$ و$x+2y\le6$. التقاطع (2,2) يعطي 16، والمحاور (4,0) يعطي 12 و(0,3) يعطي 15. Baseline (4,0) 12 فيكون التحسن 4. التحقق اليدوي من الرؤوس وفحص الصحيح يؤيدان الحل. جرّب جعل $x\ge5$ مع $x+y\le4$ و$y\ge0$ لترى infeasible.
- **التنفيذ.** `ProblemValidation.linear` يفحص أن لكل variable معاملًا مستقلًا في كل قيد، واتساق القيم وأسماء الصفوف. حد 120 variables و80 constraints. اتجاه الهدف والحدود تُترجم حرفيًا. اختفاء upper/lower مع تحسين بلا سقف حالة ممكنة في النموذج العام.

### 17.2 Transportation

**Origins/Supply** المصادر وسعاتها، **Destinations/Required quantity** الوجهات والطلب، **Shipping lanes** الصفوف المسموحة: Lane label، Source، Demand، Unit cost، Baseline. Whole quantity مفتاح شامل. عرّف $x_{ij}$ الكمية المنقولة من مصدر $i$ إلى وجهة $j$ فقط إذا الرابط في مجموعة $E$. قلّل $Z=\sum_{(i,j)\in E}c_{ij}x_{ij}$. لكل مصدر $\sum_{j:(i,j)\in E}x_{ij}\le s_i$، ولكل وجهة $\sum_{i:(i,j)\in E}x_{ij}=d_j$. $x_{ij}\ge0$، وWhole يضيف $x_{ij}\in\mathbb Z$. لا يُشترط استنفاد سعة المصدر.

- **الافتراضي.** Cairo 200 عند 5، Giza 400 عند 7، Alexandria 1000 عند 12؛ الوجهة Customer hub كمية 500. لوجهة واحدة وبدون قيود أخرى املأ الأرخص أولًا؛ اختر 200 ثم 300 ثم صفر. $Z=5(200)+7(300)+12(0)=3,100$. Demand residual صفر، Giza slack 100، Alexandria slack 1000. Cairo slack صفر. Baseline (0,0,500) = 6,000؛ وفر 2,900 (48.33%).
- **مثال طالب.** Origins A=4 وB=4، وجهتان P=3 وQ=2، lanes A→P تكلف 2 وA→Q تكلف 9 وB→P تكلف 5 وB→Q تكلف 1. كل وجهة يمكنها أخذ كل طلبها من رابطها الأرخص مع الالتزام بالسعة، إذًا optimum (3,0,0,2) بقيمة 8. Baseline (1,1,2,1) feasible ويكلف 22، والوفر 14. انزع B→Q واضطر Q إلى A، والهدف يرتفع؛ انزع كل وصلات Q فيتعارض طلبها الموجب مع مساواة صفر.
- **السؤال الشفهي.** هل النموذج يختار مسار قيادة على الطرق؟ يحدد توزيع كميات على links المدخلة وتكلفتها الثابتة للوحدة. التوجيه على شبكة الطرق وسعة شاحنة فردية خارج صيغة النقل هنا.

### 17.3 Warehouse Allocation

القرار أي مخزن يغطي أي نقطة طلب. نفس بناء `AllocationFormulation` لكن الـSupply هنا **Available stock**، و`Fulfillment lanes` eligibility وUnit cost. **Demand points** تمثل الطلب الذي يجب تغطيته. Import من مخزون ERP حيث يتيحه المحرر يملأ مدخلات قراءة؛ التخصيص لا يحجز. الهدف $\min\sum c_{wd}x_{wd}$، والحد لكل مخزن مجموع outgoing ≤ Available والطلب لكل نقطة مجموع incoming = Required، ومع Whole يكون صحيحًا وغير سالب.

- **الافتراضي.** North 80 بسعر تخصيص 2، Central 160 عند 4، Retail orders=120. استخدم $80$ ثم $40$ = $160+160=320$، Baseline كل 120 من Central =480؛ وفر 160. لدى Central slack 120.
- **مثال طالب.** East سعة 2 وتكلفة 3 وWest سعة 6 وتكلفة 4، نقطة واحدة 5، أضف رابطين. الشغل الأرخص ممتلئ والثاني يغطي الباقي: (2,3)، تكلفة 18، وBaseline (0,5) =20. لو Available من East أصبح صفرًا، تتغير الصيغة والحل إلى (0,5) وتقل فائدة المقارنة. التكلفة خطية وموحدة للوحدة في الرابط.

### 17.4 Resource Allocation

**Resource providers** منشآت أو فرق، Capacity ساعات متاحة؛ **Requirements** مجموع ساعات مطلوبة بكل مهمة؛ **Eligible assignments** السماح والتكلفة بالساعة. $x_{pr}$ ساعات مزود $p$ على Requirement $r$. الهدف $\min\sum c_{pr}x_{pr}$. لكل provider $\sum_{r:(p,r)\in E}x_{pr}\le C_p$، ولكل requirement $\sum_{p:(p,r)\in E}x_{pr}=D_r$. ركز على اتجاه الجمع. إذا مزود يشتغل على مهمتين، حد سعته يشمل الإثنتين مش سعة مستقلة لكل رابط.

- **الافتراضي.** Internal team 24 عند 60، Contract team 48 عند 95، Packing shift=40. (24,16) يعطي $1,440+1,520=2,960$، baseline (0,40) =3,800، وفر 840.
- **مثال طالب.** مزود A سعته 2 ومزود B سعته 5، Requirement X=2 وY=3. أضف A→X عند 4 وB→X عند 7 وB→Y عند 7. Y لا يغطيها سوى B، والأرخص لـX هو A، إذًا (2،0،3) بتكلفة 29، والمقارنة (0،2،3) =35. أضف A→Y عند 1 وقيد سعة A ثابت؛ المنفعة الحدية من A مقابل B أكبر لـY، فينقل الساعتين إلى Y. أهلية الرابط لا تمثل تلقائيًا فترات التداخل أو مهارات مركبة.
- **Validation للعائلات الثلاث.** حد 30 sources و30 demands و120 routes، تسمية فريدة ولكل source-demand pair رابط واحد. Capacity وDemand غير سالبتين، وWhole يطلب أرقامًا صحيحة لها. Unit cost غير سالب. ظهور 0 كمعامل لمتغير تابع لمصدر آخر جزء صحيح من مصفوفة القيد، لا تحويلًا لمدخل ناقص. حل متعدد الوجهات قد يحتاج تغيير خطة محلية للحصول على optimum عالمي.

### 17.5 Economic Order Quantity

اختيار دفعة لصنف واحد بتكلفة طلب ثابتة وطلب سنوي معلوم ثابت، وتكلفة تخزين خطية، وتجديد دفعة واحدة، دون عجز أو خصم كمية في النموذج. **Annual demand** $D$ وحدة/سنة، **Ordering cost** $S$ مصروف لكل طلب، **Annual holding cost** $H$ مصروف الوحدة سنويًا. **Whole units** يقيد $Q$ للأعداد الصحيحة الموجبة، و**Baseline order quantity** حجم الطلب الحالي.

$$
C(Q)=\frac{DS}{Q}+\frac{HQ}{2},\quad Q>0,\qquad
Q^*=\sqrt{\frac{2DS}{H}}.
$$

عدد الطلبات السنوي $D/Q$ ومتوسط المخزون $Q/2$ في النموذج. اشتقاق $C'(Q)=-DS/Q^2+H/2$ ووضعه صفرًا يعطي الجذر. $C''(Q)=2DS/Q^3>0$ فيدل على minimum. في الـcontinuous تتساوى تكلفة الطلب والتخزين هناك. في integer يتقارن أقرب حجمين موجبين حول الجذر؛ البرنامج يقارن إشارة $C(Q+1)-C(Q)$ دون تقريب مضر ويختار الأصغر عند التعادل.

- **الافتراضي.** Enter D=10,000 وS=100 وH=2، Continuous، Baseline=500. $Q^*=\sqrt{1,000,000}=1,000$. $1,000,000/1,000+2(1,000)/2=2,000$ سنويًا. Baseline $2,000+500=2,500$، فرق 500.
- **مثال طالب.** D=8 وS=3 وH=4، Whole units، Baseline=2. $Q_c=\sqrt{12}\approx3.464$، $C(3)=8+6=14$ و$C(4)=6+8=14$. اختيار $Q=3$ يوافق قاعدة التعادل. $C(2)=12+4=16$، وفر 2. هذا يختبر تحليل الدالة الصحيحة بدل تقريب الجذر إلى أقرب واحد فقط.
- **التنفيذ.** `EoqModel.solve` يستخدم decimal sqrt وتحققًا مستندًا للتساوي أو الجيران. $D,S,H$ يجب أن تكون موجبة. إخراج القيد في هذا النموذج ليس LP أو MILP، ولا دالة هدف خطية بسبب $1/Q$. قيمة الشراء نفسها غير محسوبة ضمن objective.

### 17.6 كيف تُقرأ النتيجة برمجيًا؟

`scenarios.js` يكوّن نفس `solvePayload` المستخدم لنموذج العرض في `formulation.js`، والمحرر يشكل الصفوف و`MathematicalFormulation.jsx` يعرض الحدود والدلالة والأرقام. `POST /api/v1/optimization/solve` يتحقق من shape وحدود المدخل، و`OptimizationService` يحدد الفرع. `AllocationFormulation.build` يحول القوائم إلى `LinearProblem`. `OjAlgoSolver` يمرر `weight` و`integer` و`lower/upper` لكل متغير، وينشئ Expression للقيود، ثم `minimise()` أو `maximise()`. يوجد سقف وقت 2,000 ms و20,000 iteration كما في الخيارات، وتوازي داخلي محدد، وسقف طلبين متزامنين في الخدمة. لا يلزم أن نحدد أسماء خطوات وخوارزمية المكتبة الداخلية لنشرح هذه الواجهة.

`SolutionVerifier` يتحقق مستقلًا من التعيين والـbounds والـintegrality والقيود، يعيد حساب objective ويقارن قيمة المكتبة ضمن tolerances، ويحسب النتائج المتاحة للنشر مثل slack والقيود وbaseline. إذا الحل feasible فقط يُعلن ذلك. تغيير الـDraft يلغي الجواب المرتبط حتى لو returned متأخرًا. إدخال $5×200+7×300+12×0$ بعد solve يوضح الإسناد من بيانات الخادم. مراجعة الأرقام التعليمية تمت بحساب مستقل وتعويض صريح، والقبول شاهد فعلي للمجموعة الافتراضية. [OR foundation](docs/ACADEMIC_OR_FOUNDATION.md)، [القبول البصري والديناميكي](docs/OR_MATHEMATICAL_FORMULATION_CHECKPOINT.md)، [Formulation](Frontend/src/features/optimization/formulation.js)، [OjAlgoSolver](Backend/src/main/java/com/distribumind/modules/optimization/OjAlgoSolver.java)، [EoqModel](Backend/src/main/java/com/distribumind/modules/optimization/EoqModel.java).



<a id="ch18"></a>
## 18. تحليل What-If

**Baseline** وصف الحالة المرجعية و**Snapshot** لقطة تُحفظ مع الحساب. ما يجيبه What-If هو «لو أدخلت هذه الفرضية، ماذا ينتج عن المعادلة؟». **Sensitivity** مقارنة النتيجة بعد تعديل فرضية واحدة؛ مثل تكلفة مركبة ±500. افتح `What-If` بصفة Manager، اختر New Scenario والنوع واسمًا وفترة، املأ الحقول بترتيبها، Save ثم Run. اعرض baseline وproposed وdelta والافتراضات. Explain ينظر إلى نتيجة محسوبة بدل إدخال قيود جديدة. الأمثلة التالية حساب يدوي لبيانات افتراضية؛ القيم التي تتطلب snapshot تختار لها من العرض سجلًا مطابقًا أو تقرأ baseline الذي ظهر فعلًا.

| النوع والحقول | المدخل والمخرجات والمعادلة الفعلية | تفسير وحدود |
|---|---|---|
| New warehouse — `setupCost,monthlyRent,months` | أدخل 20,000 و4,000 و6. من baseline صفري للتكلفة الإضافية إلى Setup 20,000، Rent 24,000، Total 44,000. لقطة الفترة عدد posted receipts كسياق | الشهور عدد صحيح من 1 إلى 120. لا توجد فرضية حساب مبيعات أو زمن خدمة من مجرد فتح الموقع |
| Wholesale price change — `productId,newUnitPrice,volumeChangePercent` | اختر صنفًا يباع في الفترة. افترض 100 وحدة، إيراد السطور 2,000 وتكلفة 1,200. Enter 22 و−10%. الحجم 90، الإيراد المقترح 1,980، التكلفة 1,080، gross 900 مقابل 800 | التغير في الحجم من المستخدم وفيه bounds −100% إلى 1,000%. متوسط تكلفة المرجع 12. لو بيانات التكلفة ناقصة يخفي gross، ولو لا مبيعات يرفض. المثال يستبعد الائتمان والضرائب وتخصيص الشحن |
| Larger purchase — `productId,warehouseId,baselineQty,baselineUnitCost,newQty,newUnitCost` | اختر مخزنًا فيه 100 بتكلفة 1,200. أدخل baseline 20×15 مقابل 50×14. الإنفاق 300→700، الوحدات 120→150، WAC = 1,500/120=12.5 مقابل 1,900/150≈12.6667 | الكمية الجديدة أكبر. لقطة الرصيد الحالي مع receipts في الفترة سياق. غياب قيمة الافتتاح لرصيد موجب يخفي WAC. خصم المورد وحده قد لا يحسن WAC |
| Additional vehicles — `vehicleCount,vehicleCapacityKg,monthlyCostPerVehicle` | لو الأسطول المسجل الصالح بوحدة kg سعتُه 3,000، أدخل 2 و500 و8,000. السعة 4,000 kg والتكلفة الإضافية الشهرية 16,000؛ الوقفات المسلمة في الفترة سياق | العامل Qty صحيح 1–1000. السعة theoretical registry، ولا تحسب التسليم المتوقع أو نسبة punctuality |
| Customer credit increase — `customerId,newCreditLimit,additionalCreditSales` | اختر عميلًا بحد 10,000 وانكشاف 6,000، أدخل 13,000 و2,500. الانكشاف 8,500 والمتبقي 4,500 مقابل 4,000 | يقارن بالحد الحالي ويرفض الحد المقترح الأقل؛ الائتمان الجديد مبيعات مفترضة غير مدفوعة. تاريخ التحصيل والمخاطر خارج الحساب |
| Supplier change — `supplierId,productId,comparisonQty,newUnitCost,newLeadDays` | اختر Baseline supplier وصنفًا لهما receipts مقبولة. لو 100 مقبولة × 12 وقيس 5 أيام متوسطًا، أدخل 60 و11 و7؛ تكلفة المقارنة 720→660 والـlead 5→7 أيام | سعر الأساس الموزون `spend/accepted`. lead متوسط فرق تاريخ receipt وPO للسطور المطابقة. لا جودة أو freight مضمّن بغير مدخل |

`ScenarioCalculator.calculate` يختار الفرع طبقًا لـenum. الحقول يجب أن تطابق المطلوب، والقيم الاعتيادية من 0 إلى 1,000,000 وبحد أربع منازل عند المدخل. المدة يجب أن تكون مرتبة بتهيئة الواجهة وفق عقد `YYYY-MM-DD/YYYY-MM-DD`. `metric` يقرب إلى أربع منازل، والدلتا = Proposed−Baseline، والنسبة = delta/abs(baseline) عند مقام غير صفري. Snapshot «الرصيد حالي» يختلف عن «الاستلام وقع خلال الفترة». OR يختار أفضل قيم، What-If يحسب ما فرضته، Forecasting يقدّر مستقبلًا وفق نموذج وبيانات، وAI يشرح المدخل والنتيجة ضمن الإذن. [المحرر](Frontend/src/features/modules/ScenariosPage.jsx)، [الحاسبة](Backend/src/main/java/com/distribumind/modules/planning/application/service/ScenarioCalculator.java)، [مسار السيناريو في وثائق المشروع](docs/PROJECT_CONTEXT.md/decision-intelligence/what-if-and-ai.md).

<a id="ch19"></a>
## 19. مساعد الذكاء الاصطناعي

**AI** اسم عام لأساليب مساعدة آلية في مهام الإدراك والقرار. **LLM** نموذج لغوي يمكنه توليد شرح؛ **prompt** طلب وتعليمات النموذج، **context** المادة التي يطلع عليها، و**tokens** وحدات تقسيم النص التي تؤثر على الزمن والكلفة. **Hallucination** إنشاء معلومة غير مستندة لدليل. **Grounding** ربط الرد بحقائق مسموحة ومحدودة. في DistribuMind Exact values من Java أو SQL أو solver، والنص المولد أو Mock يفسر المعنى. تفسير المخرجات لا يضيف حركة ولا يعيد تقدير المبلغ.

`AssistantPage.jsx` تعرض المحادثات، وتستخدم `AssistantController` تحت `/api/v1/assistant/conversations`. دور المستخدم والملكية إلزاميان حتى لو وصل id من العميل. `AssistantQuestion` يحوّل سؤالًا عربيًا أو إنجليزيًا إلى intent محدود، ويستنتج التاريخ وعناصر مسموحة فقط، مثل `warehouse:CODE` و`product:SKU` و`customer:CODE`. `AssistantQueries` تستخرج المسموح من BI أو Finance أو OR أو latest Manager-owned What-If. Java تحفظ حالة الطلب وتستخرج facts محدودة. `AiServiceClient` يرسل إلى Python بـinternal Bearer، و`Pydantic` يحدد نحو العقد، ولا تصل مفاتيح المزود إلى React. Java تستخدم معاملات قصيرة حول البيانات، واستدعاء المزود خارج معاملة DB مفتوحة. الحقول المحمية والمحادثات المحتوية على حقائق الإدارة تظل مقيدة بعد سحب الدور، مع quota ومفتاح هوية request وRetry محدد للمحاولة القابلة للاسترداد.

`FastAPI` يستقبل Intent canonical وperiod وحتى 12 fact وحتى 6 limitations. الأسئلة الخام والـhistory ومعرّفات/أسماء سجلات ERP خارج هذا السياق المرسل. `AI-Service/app/security.py` يتحقق من سر الخدمة، و`app/routers/assistant.py` يعيد الرد المحلي أو المتولد حسب تهيئة المزود. Mock يستخدم نصوصًا تعليمية ثابتة في العربية أو الإنجليزية. في real mode Auth وAsync client وSDK وحد وقت. prompt يطلب شرحًا بلا أرقام، وPython تتحقق من وجود أحرف عددية وتستبدل الرد برسالة محلية إن ظهرت. هذا يقلل مساحة اختلاق الأرقام بينما UI تعتمد الحقائق الدقيقة الموثقة. فشل المزود يرجع تصنيفًا للنطاق أو timeout أو بديلًا محليًا حسب المسار؛ سير ERP مستقل عن قدرته على التوليد.

| سؤال للتجربة | الدليل وكيف يأتي الرقم |
|---|---|
| `Net sales from 2026-12-01 to 2026-12-14` | في عرض الشركة Scope: EGP 25,631 بعد الائتمان المعتمد. `SalesIntelligence` عبر Java، لا من نص المزود |
| `ما هي القيمة الحالية لمبلغ EGP ١٠٠٬٠٠٠ بعد ٦ أشهر بمعدل ٢٥٪؟` | EGP 89,442.72 من الحاسبة المالية. القبول المعزول تحقق من العربية والإنجليزية |
| `Explain the transportation demo` | تشغيل موجود على بيانات synthetic الافتراضية، 3,100 مقابل 6,000 والفرق 2,900 |
| سؤال latest What-If | أحدث نتيجة محفوظة لصاحبها المؤهل. مثال checkpoint 100→150. لا تعدّها نتيجة عامة لكل مستخدم |
| طلب إصدار فاتورة أو سحب تاريخ عميل حر | Intent خارج القراءة المقيدة؛ الوصول المالي والعمليات الفعلية لها وسائل مستقلة |

الأدوار في هذا workspace: Manager وSuper Admin oversight المصرح، Admin محدود للمقاييس المسموحة والاستشارة. Finance-only وWarehouse لا يحصلان على هذا المسار بمجرد دورهما التشغيلي. AI ضمن هذه النسخة لا يستعمل تدريبًا أو agent مستقلًا أو RAG مفتوحًا أو forecasting إحصائيًا. الوضع الحقيقي configurable وجرى اختبار preflight واستجابة stub؛ live Claude لم يُختبر في القبول. [Checkpoint](docs/ADVANCED_AI_INTEGRATION_CHECKPOINT.md)، [AssistantService](Backend/src/main/java/com/distribumind/modules/assistant/AssistantService.java)، [FastAPI contract](AI-Service/API_CONTRACT.md)، [Python assistant](AI-Service/app/routers/assistant.py).

<a id="ch20"></a>
## 20. الاختبارات وضمان الجودة

| أسلوب | معنى ودليل |
|---|---|
| Unit | اختبار منطق محدد بمعزل عن خدمات خارجية. `OptimizationServiceTest` يتحقق من transportation، disconnected demand، infeasible baseline، وقبول feasible incumbent بعد تحقق مستقل. `FinancialModelsTest` يحمي التقريب وقواعد المالية |
| Integration وDB | تربط خدمات بـPostgreSQL مع Flyway. `GoodsReceiptConcurrencyIntegrationTest` يثبت أن draftين لا يتجاوزان الباقي وأن سحب التعيين المتزامن يمنع الأثر. `DisposablePostgres` مسار اختبار معزول يستخدم Testcontainers عند توفر Docker |
| Migration / Snapshot | `V34SnapshotPostgresTest` و`V23UpgradePostgresTest` و`V12MigrationPostgresTest` تتحقق من نقاط ترقية وسلامة تاريخ. قبول V46 وPDF من [Checkpoint الفاتورة](docs/PRINTABLE_SALES_INVOICES_CHECKPOINT.md) |
| API وSecurity | `JwtAuthenticationFilterTest` و`MockOtpModeTest` و`AssistantPostgresIntegrationTest`. Negative يحمي unauthorized أو revoked، وpositive يحمي قبول الصالح. fixture بيانات منظمة يمكن إعادة استخدامها. Mock تعاون بديل لا يربط live provider |
| Browser / End-to-End | Chrome يمر بأدوار وشاشات، من اعتماد PO واستلام وحجز إلى proof وفاتورة وتنزيل وتخصيص وإرجاع. يسمح بملاحظة الحالة المرئية. اختبارات `formulation.test.js` تحمي تغييرات المدخل والصفوف وعلاقة preview بالعقد |
| Boundary / Regression / Acceptance | الحدود مثل 30/31 يومًا للتأخير، capacity = demand، وإذن مصدر/وجهة. Regression يعيد اختبار سلوك مقبول؛ Acceptance يثبت صلاحية نطاق العرض للمستخدم. `Lint` يفحص قواعد مصدر، وproduction build يثبت التحزيم |
| Mock integration في AI | مشروع Python فيه اختبارات contract والمزود stub وready والأخطاء والتوكن الداخلي، والأرقام من facts. لا تُعامل نتائج stub كاتصال مدفوع |

**آخر قبول.** 35 اختبار backend، وثلاثة اختبارات Mock OTP مستهدفة في تشغيل منفصل، و21 frontend، وESLint واثنان production builds، دون جمع تاريخي. Chrome تحقق من المعاملة على restored copy وDashboard وBI وProfitability وWhat-If وEnglish Mock Assistant وكل نماذج OR الخمسة. حسابات TVM لها شاهد من checkpoint واللقطات المسجلة، وmobile/Live Edit لصياغة OR شاهد منفصل سابق مقبول. OTP المدير نجح؛ طلب anonymous invoice رُفض، Finance سُمح، Admin العادي رُفض، scope المخزن وforeign origin وforwarding اتفحصوا. Phase E activation وسحب الدور جاءت شواهدها من checkpoints سابقة مقبولة.

**شواهد فعلية.** المعاملة لها [لقطة Dispatch](artifacts/academic-priority/final-release-verify-d4644fe72e/dispatch-stock-issue.png) و[ملف A4](artifacts/academic-priority/final-release-verify-d4644fe72e/INV-2026-000001.pdf) و[تقرير Assertions](artifacts/academic-priority/final-release-verify-d4644fe72e/final-results.json). اللقطات والتسجيلات أدلة محفوظة من تشغيل سابق.

**Persistence.** النسخة `academic_demo_20261214T013336Z.backup` استعيدت بنجاح في disposable cluster. الـrestart الموثق استخدم `final-build-8e61cbed` مع ثبات بصمات الرصيد ومستند الفاتورة وعدّ الطلبات والقبض والحركات. GO لعرض 15 ديسمبر على السيناريوهات الموثقة، مع historical gaps وMock. التحقق ده لا يمد الدليل إلى توقعات performance العامة أو اعتماد ضريبي أو اتصال Claude حي. [القبول النهائي](FINAL_ACADEMIC_ACCEPTANCE.md)، [حزمة الأدلة](docs/academic-release/ACADEMIC_EVIDENCE_PACK.md)، [اختبار السباق](Backend/src/test/java/com/distribumind/modules/procurement/GoodsReceiptConcurrencyIntegrationTest.java)، [اختبارات OR](Backend/src/test/java/com/distribumind/modules/optimization/OptimizationServiceTest.java).

<a id="ch21"></a>
## 21. تشغيل العرض والمناقشة العملية

الأوامر أدناه للمقدم وقت العرض. لم تُنفذ لكتابة الدليل. لمشاهدة عرض قائم افتح `http://127.0.0.1:15892/login`. لو مسؤول العرض يحتاج التشغيل من CMD، مسار العمل الصحيح والأوامر:

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
call START_DEMO.cmd
```

```cmd
call STOP_DEMO.cmd
```

الـlauncher يحتاج Python متاحًا، ويتحقق من toolchain المطلوبة ووجود Java وPostgreSQL والـbuild المختار وبيئة Python للـAI. Node/npm وMaven مطلوبان عند تحضير build واختبار منفصل، وملفات العرض المنتَجة موجودة بالفعل حسب تقرير القبول. UI 15892، Spring 18892 وصحته `/actuator/health`، PostgreSQL 55492 باسم `academic_demo`، وMock AI 18092 جاهزيته `/ready`. جميعها 127.0.0.1 في العرض. المخرجات في `artifacts/academic-demo/logs`، والـPGDATA في `artifacts/academic-demo/postgresql`، واختيار build في ignored `runtime/release-build.txt`. لا تعرض محتوى runtime في الفيديو أو الشاشة. عند فشل صحة خدمة، اقرأ log المكوّن وتحقق من build أو port؛ شغّل/أوقف الـdemo المملوك عبر launcher، وقاعدة البيانات تُعاد قراءتها بنفس البيانات عند الإقلاع. backup موثق منفصل، وأي استعادة لتدريب كتابة في disposable cluster معزول. المتصفح يستعمل Mock OTP Screen في العرض، دون رمز ثابت في الدليل.

| شخصية العرض | حساب اصطناعي |
|---|---|
| Manager | `demo.manager@distribumind.test` |
| Super Admin وAdmin | `demo.super@distribumind.test` و`demo.admin@distribumind.test` |
| Finance وPurchasing | `demo.finance@distribumind.test` و`demo.purchasing@distribumind.test` |
| Warehouse Cairo/Giza/Alexandria | `demo.warehouse.cairo@distribumind.test` و`demo.warehouse.giza@distribumind.test` و`demo.warehouse.alex@distribumind.test` |
| Sales وDelivery Coordinator وDriver | `demo.sales@distribumind.test` و`demo.delivery.coordinator@distribumind.test` و`demo.driver@distribumind.test` |

1. سجّل كمدير واعرض Dashboard. الجلسة نفسها عملية مصادقة، وفتح البطاقات قراءة. اشرح PO لقطة جاهزة وGoods Receipt وStock Health قبل/بعد من قبول المعاملة.
2. افتح Sales Order وFulfilment ثم Delivery. اشرح الفرق بين Pack وDispatch وProof، واعرض مستندًا موجودًا. أي Confirm أو Post أو Dispatch أو إثبات جديد يكتب أثرًا ولا يدخل العرض المقروء.
3. افتح Invoices و`DM-INV-0002`، Preview وDownload PDF قراءة invoice وتنزيل ملف محلي، والعمل على sandbox حين تحتاج إصابة مسار إصدار أو تخصيص دفعة. راجع Payments وReturns موجودين.
4. افتح BI ثلاثة تبويبات وحدد 1–14 ديسمبر، All عند المقارنة. اشرح الفرق بين Header وNet وContribution. TVM أدخل 100,000، نصف سنة ومعدل 25% واعرض الحساب الاستشاري.
5. OR: Load Demo ثم Transportation، راجع القيود ثم Solve، 3,100 مقابل 6,000؛ انتقل EOQ، 1,000 و2,000. تعديل مدخلات OR/hypothetical TVM لا يحرّك المخزون.
6. What-If اعرض سيناريو محفوظًا جاهزًا. Save/Run يكتبان بيانات السيناريو فقط. AI اسأل Net sales في نفس الفترة؛ المحادثة تخلق سجل استشارة دون تغيير أرقام ERP. اقفل بالدور الإداري Finance/Super Admin لتوضيح الحدود.
7. لو العرض المرئي توقف، استخدم الأدلة المسجلة الموثقة في تقرير القبول. مدة Short Demo V2 ‏76.433 ثانية (8/8) وFull Demo ‏369.433 ثانية (20/20). المدخلات المعدلة في الفيديو مثل 3,400 نقل وقرابة 1,095 EOQ تختلف عن الافتراضي.

[دليل التشغيل والأدوار](DEMO_GUIDE.md)، [قبول التشغيل والملفات المرئية](FINAL_ACADEMIC_ACCEPTANCE.md).

<a id="ch22"></a>
## 22. إحصاءات الشفرة

من جذر المشروع أمر القراءة `python -B verification\academic_priority\source_inventory.py`. يعد الملفات tracked أو unignored ضمن اختيار محدد ويقرأ UTF-8 physical lines، بما فيها التعليقات والأسطر الفارغة. تجاهل generated bundles وartifacts غير الداخلة في النطاق. هذه أعداد الجرد المعاد تشغيله للمصدر والتي تطابقت مع التقرير، مع عرض Markdown **قبل الدليل** حسب خط الأساس الموثق لأن الدليل نفسه يضيف ملفًا وسطورًا بطبيعته.

| الحزمة | الملفات | الأسطر |
|---|---:|---:|
| Java main | 208 | 18,786 |
| Java test | 22 | 4,115 |
| JS | 9 | 875 |
| JSX | 35 | 5,150 |
| CSS | 9 | 487 |
| AI Python | 21 | 2,958 |
| Verification Python | 18 | 4,524 |
| Flyway SQL | 42 | 1,612 |
| Markdown قبل الدليل | 92 | 10,784 |

عدّ تقريبي منفصل على أشجار المصدر بإزالة comments وstrings/text blocks ثم regex لعلامات تصريحات الأنواع والتوقيعات. أنواع متداخلة تُحتسب، ولا يُعدّ الاسم الوارد في تعليق أو نص. النتيجة تُستخدم كإشارة لحجم سطح الشفرة.

| المؤشر التقريبي | Java main | Java tests |
|---|---:|---:|
| `class` declarations | 176 | 25 |
| `interface` declarations | 30 | 0 |
| `record` declarations | 259 | 4 |
| `enum` declarations | 28 | 0 |
| رؤوس Methods مرصودة | 1,769 | 180 |
| Constructors مكتوبة بتوقيع مرصود | 193 | 3 |

في JSX رُصد 92 تصريح `function` اسمه PascalCase عبر 35 ملفًا، وهو proxy لعدد المكوّنات من هذا الشكل وقد يستثني arrow/memo ويضم دالة تقنية. لتكرار العد التقريبي، امسح comments/string literals بمحلل مناسب، ثم اجمع `\b(class|interface|record|enum)\s+([A-Za-z_$][\w$]*)`، وميّز constructor بتطابق الرأس مع اسم نوع وعدّ Methods بتوقيع يبدأ في مطلع السطر مع نوع return ثم الاسم وقوس المعاملات. فلتر كلمات return/throw ونظائرها. بعض generic annotation أو رؤوس تمتد على أسطر/نفس السطر، وconstructors الضمنية وrecord accessors التي يولدها المترجم خارج السطح المرصود. للحصول على حصر دقيق للـdeclarations استخدم AST parser واحسب explicit methods/constructors والأنواع المتداخلة بتعريف منشور. **LOC** لا يقيس صحة قيد مخزون أو وضوح الحدود أو جودة اختبارات concurrency. [منهج الجرد](verification/academic_priority/source_inventory.py)، [الجرد السابق](ACADEMIC_TECHNICAL_INVENTORY.md).



<a id="ch23"></a>
## 23. بنك أسئلة المناقشة

اقرأ عمود الرد بصوتك أولًا، ثم استخدم التفسير والمرجع لو الدكتور طلب «فين في المشروع؟».

### 23.1 مبتدئ وأعمال

| السؤال | رد قصير | توسيع ومرجع |
|---|---|---|
| بتبيعوا إيه كمشروع؟ | بندير دورة شركة توزيع من الشراء للمخزون، ومن البيع للتسليم والتحصيل، ومعاها أدوات قرار. | اشرح مثال 80 محجوزة و50 خرجت من [الفصل 4](#ch04) |
| ليه ده أكتر من CRUD؟ | الأمر الواحد يغير أرصدة وسجلات مترابطة تحت شروط. | Dispatch يضبط Plan ويثبت issue ويحتفظ بالحدث. Save لمنتج مثال CRUD بينما هذا workflow |
| SKU ليه والمنتج له اسم؟ | الكود هو مفتاح تحديد الصنف للتشغيل. | اسم عرض وتصنيف ووحدة لها استخدامات أخرى. [الفصل 2](#ch02) |
| Category وUnit بيعملوا إيه؟ | واحدة تصنيف والتانية معنى الكمية. | وحدة الكتالوج الحالية تؤثر على تجميع كميات BI التاريخية |
| المورد والعميل والـPrice List؟ | المورد يبيع لنا، العميل يشتري، والقائمة مصدر سعر محتمل. | سعر الفاتورة الملتقط وتكلفة حركة المخزون مفهومان مستقلان |
| Dashboard مقابل BI؟ | Dashboard رؤية عمليات سريعة، BI يحدد الفترة ويقارن المعنى. | طابق December scope وbilled، وميّز net بعد credit |
| إمتى نسجّل Goods Receipt؟ | لما فيه بضاعة وصلت، والتأثير عند Post. | PO إثبات التزام وGR إثبات قبول، وممكن الاستلام يبقى جزئيًا |
| Stock Health ليه؟ | يحوّل الرصيد وحد الطلب إلى صف إجراء للمتابعة. | Out of stock يختلف عن Fully reserved. [الفصل 15](#ch15) |
| ليه النقل له عهدة؟ | مرحلة وسط تحفظ المكان والمسؤولية. | كمية وقيمة خرجتا من مصدر وتستقران في الوجهة عند Receive |
| الفرق بين Sales Order وInvoice؟ | الأول اتفاق توريد، والثاني مطالبة عن مؤهل مُسلّم. | 80 طلب و50 مُرسل ومثبت، EGP 1,000 على ما أثبت |
| ليه Billing PDF له snapshot؟ | الفاتورة الصادرة لازم يعاد عرضها كما صدرت. | تغييرات اسم العميل أو كتالوج المنتج لاحقًا لا تستبدل المستند الأصلي. [الفصل 3](#ch03) |
| لو الدفع أعلى من الفاتورة؟ | نخصص المبلغ المستحق وتفضل الزيادة unapplied. | في القبول 1,200 قبض و1,000 allocation و200 غير مخصص |
| ليه الإرجاع يحتاج فحص؟ | قبول رجوع العميل لا يعني أن كل القطع صالحة للبيع. | المنتج المرتجع الفعلي والقيمة والائتمان مسارات موثقة. [الفصل 4](#ch04) |
| المركبة والسائق ليه جزء من الشروط؟ | الإرسال فعل تحميل وخروج بموارد ومعيّنين فعليين. | تكشف فحوص السعة والتعيين تجاوز الوزن أو التشغيل خارج نطاق مسؤول |
| Notifications وAudit مختلفان إزاي؟ | الإشعار يوصّل معلومة، وAudit يوثّق مين عمل إيه ومتى. | Read notification قد يغير حالة استلام الرسالة ولا يغير أثر المعاملة |
| Demand Planning متاح؟ | فيه placeholder والحد والتنبيه لهم وظائف حالية. | Forecasting مؤجل واسم route لا يعطي نموذجًا إحصائيًا. [الفصل 3](#ch03) |

### 23.2 متوسط وتقنيات

| السؤال | رد قصير | توسيع ومرجع |
|---|---|---|
| ليه Java؟ | أنواع قوية وBigDecimal وعقود خدمات وبيئة Spring تناسب ERP. | الاختيار مفيد لو استطعنا تحديد transaction وحدود الحساب. [الفصل 7](#ch07) |
| ليه Spring Boot؟ | يجمع web وsecurity وpersistence وvalidation في تطبيق واحد منظم. | `BillingController` مثال للعقد وطريقة `@PreAuthorize` لاختيار أدوار |
| ليه React وVite؟ | شاشات قابلة للتركيب، بإدارة حالات شاشة وفرز وتحزيم production. | اختيار نموذج OR يولد محررًا مختلفًا ويعزل stale result |
| ليه PostgreSQL؟ | قيود وatomic transactions وrow locks وأدوات backup. | JPA للجداول المرجعية وJDBC للاستعلامات المجمعة. [الفصل 14](#ch14) |
| ليه Python للـAI؟ | سطح FastAPI typed مع SDK للمزود وخدمة معزولة. | Java تحتفظ بسلطة ERP، وPython تفسر Context مسموح فقط |
| ليه modular monolith؟ | معاملات ERP مشتركة وmodules بأدوار، ونشر محلي أبسط. | AI مشروع جانبي bounded، وتوزيع كل ERP لخدمات يُعقد الاتساق |
| يعني إيه REST وDTO؟ | HTTP contract بصورة JSON، وDTO شكل بيانات يتبادلها الطرفان. | `OptimizationModel.Result` يعمل لعقد UI بدون exposing records التشغيلية |
| Git بيقدم إيه؟ | سجل تغييرات وفروع وفروق قابلة للمراجعة. | عمل الإصدار على فرع أولوية وحماية migrations السابقة. [الفصل 12](#ch12) |
| هل lint اختبار عمل؟ | هو فحص قواعد المصدر. | Build يختبر التحزيم، وChrome يختبر الزيارة والتنزيل، وDB integration يختبر أثر القيد |
| مؤشرات الجودة؟ | تحقق المعاملات، ضبط الأمن، والقدرة على إعادة التشغيل. | LOC سياق حجم ضمن تعريف، وليس نسبة جودة. [الفصل 22](#ch22) |

### 23.3 متقدم في OOP وSoftware Engineering

| السؤال | رد قصير | توسيع ومرجع |
|---|---|---|
| فين Polymorphism بالضبط؟ | `solver.solve(problem)` بينما النوع `LinearSolver` والكائن `OjAlgoSolver` أو بديل اختبار. | يختار JVM override الفعلي، وSpring يناجي `doFilterInternal` كحالة أخرى. [الفصل 9](#ch09) |
| فين Abstraction بالضبط؟ | `InventoryFacade` تعرض reserve وissue وrestock. | المتصل يفهم المهمة والتوقيع دون معرفة جداول الحركة |
| Abstraction وEncapsulation؟ | الأول عقد «إيه»، والثاني حماية الحالة وعملياتها. | `LinearSolver` عقد، `Product.setStatus` يحرس حالة الكائن |
| الفرق بين interface وabstract class وinheritance؟ | interface عقد قابل للتحقيق، abstract class أساس ناقص التنفيذ، inheritance علاقة تعميم. | `JwtAuthenticationFilter extends OncePerRequestFilter` و`OjAlgoSolver implements LinearSolver` |
| Overloading وOverriding؟ | overload توقيع مختلف، override نفس توقيع سلوك موروث. | constructors User وOptimizationService، مقابل `doFilterInternal` |
| هل records Immutable؟ | المراجع داخلها final، والعمق يعتمد على نوعها ونسخها. | `LinearSolver.Outcome` يحمل `List`؛ قد تحتاج defensive copy |
| Association ولا Composition؟ | Product مرتبط بـCategory، والـPO يملك معنى سطوره. | تجنب رسم الوراثة لعلاقة «عنده». الاستدلال بالـlifecycle ومصدر mapping |
| هل المشروع بيطبق SOLID كامل؟ | عزل جيد في Solver والـFacade، وBilling كبير وفيه dependencies ملموسة. | حد عملي ومثال تطوير مستقبلي في [الفصل 10](#ch10) |
| Strategy وAdapter؟ | Strategy إمكان تبديل الحل، Adapter ترجمة عقد بين طرفين. | Solver seam strategy-like و`AiServiceClient` ترجمة HTTP، [الفصل 11](#ch11) |
| DTO وEntity والمستودع؟ | DTO للنقل، Entity له هوية mapping، Repository للتخزين والاستعلام. | ترتيب الرحلة `Controller→Service→Repository`؛ ليس كل projection نموذج ORM |
| UML استخدامه إيه؟ | كل رسم يجيب سؤالًا: مين، إيه، امتى، أو فين. | Sequence زمن، class علاقات، deployment عُقد تشغيل. [الفصل 13](#ch13) |
| إزاي تبيّن SDLC؟ | خُد Rule، ورّيني التصميم ثم الاختبار والقبول. | proof قبل issue من المتطلب للـcontroller لشاهد 409 ثم الفاتورة المقبولة |

### 23.4 تحديات المخزون والمالية والأمن

| السؤال | رد قصير | توسيع ومرجع |
|---|---|---|
| اتنين حجزوا نفس الصنف في نفس اللحظة؟ | معاملة مع قفل الرصيد وإعادة تحقق المتاح تمنع استخدام الوحدات مرتين. | عرّف invariant `reserved≤on-hand` واشرح لماذا قراءة مقدار الرصيد من UI لا تكفي |
| ليه الخصم عند Dispatch؟ | لحظة خروجه الفعلي وقد ثبت التحميل والموارد. | Pack يترك الحجز، Dispatch subtracts on-hand and reserved، Proof يتيح الفاتورة |
| 409 في Fulfilment معناه النظام مكسور؟ | legacy endpoint يمنع إخراجًا جديدًا خارج خطة Dispatch. | replay المثبت لا يعيد الأثر، خطوة dispatch الموثقة تنشئ أثرًا واحدًا |
| إزاي تمنع الدفع المكرر؟ | هوية مرجع/طلب وحالة وسقوف التخصيص مع row locking. | `BillingRepository` يقفل invoice/payment، وReceipt cash distinct from allocations |
| Super Admin ليه ما يعتمدش كل حاجة؟ | محتاج الدور التشغيلي الصحيح وهوية مستقلة. | read oversight لا يساوي حق `FINANCE` أو Warehouse. [الفصل 5](#ch05) |
| JWT صالح التوقيع لكن الدور اتسحب؟ | تحميل active session/authorities يراجع الحالة الحالية. | refresh rotation وsession revocation موثقة. CORS وحدها ليست إذنًا |
| Mock OTP يثبت الإنتاج؟ | يثبت flow محلي بضوابط مرئية. | قيود loopback وpreview والمنفذ وPGDATA ورفض forwarded header؛ OTP المزود الحقيقي يحتاج تحققًا آخر |
| 163 ائتمان يعني قيد إيراد؟ | جزء متاح من 529 بعد تطبيق 366. | الـ163 جزء من ledger ائتمان غير مستهلك. النقد غير المخصص 20,910 له مصدر مختلف |
| ليه 25,922 و22,140؟ | الأولى Headers مصدرة والثانية سطور لها قيم مسجلة. | نعلن الفرق 3,782؛ والـ67.02% تخص recorded contribution في نطاق 22,140 |
| ليه المساهمة مش صافي ربح؟ | حسبنا تكلفة البضاعة المسجلة في النطاق، والمصروفات الأوسع خارجه. | ممكن تشرح 14,838 = 22,140 − 7,302. [الفصل 16](#ch16) |
| ليه ما تعرضوش DSO أو CCC؟ | مقامات وأرصدة تاريخية لازمة غير كافية في العينة. | الحساب النظري موجود للتعليم، والـBI يعلن unavailable |
| ليه PV أقل من الوجه الاسمي؟ | مع معدل موجب ومبلغ مؤجل، ربطنا القيمة بتاريخ موحد. | 100,000 مقابل 89,442.72 بعد نصف سنة عند 25%. الحساسية عند معدل أو مدة مختلفة |

### 23.5 تحديات OR وAI والإصدار

| السؤال | رد قصير | توسيع ومرجع |
|---|---|---|
| solver بيعرف optimal إزاي؟ | نعطي المكتبة دالة هدف وحدود وقيود واتجاه، ونراجع status والحل عدديًا مستقلًا. | أوضح `OPTIMAL` مقابل `FEASIBLE`؛ للعرض أثبت يدويًا الحالة أحادية الوجهة بدل ادعاء خوارزمية داخلية مخصوصة |
| EOQ ليه مش Linear Programming؟ | التكلفة فيها $1/Q$، والحد الأدنى التحليلي بالجذر. | يفحص الصحيح بالمجاورة، وdefault له 1,000 و2,000 سنويًا. [الفصل 17](#ch17) |
| السعات في Resource بتتجمع إزاي؟ | لكل provider كل المهام الملحقة به، ولكل requirement كل المزودين. | اكتب جمع الصفوف والأعمدة بتسميات الاتجاه واربطها بعقد Allocation |
| الرقم بيتغير لما أكتب إيه؟ | preview يواكب معاملات المدخل، والحل القديم يتوقف عن الظهور بعد تغييره. | التعيين المعروض يأتي من backend للـscenario نفسه، والفراغ غير الصفر |
| BI وOR وWhat-If وAI؟ | BI يصف ما حصل، OR يختار الأفضل، What-If يحسب الفرضية، AI يشرح. | اعرض أربعة أفعال ومخرجاتها على نفس قرار النقل. [الفصلان 18 و19](#ch18) |
| AI ممكن يخترع الإيراد؟ | Exact figures لا تأتي من نص النموذج. | Java تستعلم بإذن، Python تستقبل facts محدودة وتستبدل النص الراجع المحتوي أرقامًا. التفسير يحتاج مراجعة للمعنى أيضًا |
| لو AI غاب؟ | المعاملات العادية مكملة والتفسير يتعطل أو يرجع حالة واضحة حسب المسار. | check readiness ومهلة وretry محدود، وMock mode للعرض |
| ليه Forecasting مؤجل؟ | يلزمه تاريخ صالح وتقييم للخطأ وتعريف سيناريو قرار قبل الادعاء بفائدته. | الإصدار قدّم قرارًا محسوبًا وقابلًا للقبول، والـplaceholder يوضح الحالة |
| Production-ready؟ | لدينا GO لعرض الجامعة على demo معزول. | يلزم عند توسيع النطاق أدلة مزود حقيقي وأمن ونشر وأداء وبيانات ضريبية وتشغيلية |
| تعمل إيه في إصدار تجاري؟ | أحدد المخاطر ثم أختبر backfills وضوابط الإنتاج قبل توسعة الوظائف. | إثباتات تسليم الترحيل التاريخية، تغطية أرصدة تكلفة وقياسات، خطة monitoring وتراجع ضمن قرار owner. [الفصل 12](#ch12) |

<a id="ch24"></a>
## 24. نص العرض الشفهي

### 24.1 ثلاث نسخ للبداية

**30 ثانية.** «DistribuMind نظام ERP لشركة توزيع جملة. بنربط أمر الشراء بالمخزون، وطلب البيع بالشحن وإثبات التسليم، وبعدها الفاتورة والتحصيل. فوق التشغيل، المدير عنده BI عشان يقرأ اللي حصل، وOperations Research وWhat-If عشان يختبر قرار، وAI Assistant يشرح الأرقام المصرّح له بيها. هوريكم مثال فيه كل خطوة بتغيّر إيه وإزاي منعنا الأثر المكرر.»

**دقيقة.** «المشكلة إن المخزن والمبيعات والمالية ممكن كل واحد يكون معاه جدول صحيح لوحده، بس النتيجة بين الجداول تتعارض. عندنا Confirm بيحجز وPack ما بيخصمش لسه، وDispatch بيخصم لما الشحنة تخرج من خطة اتفحصت. السائق المعيّن بيثبت التسليم، وبعدها المالية تصدر وتخصص التحصيل. التطبيق React مع Java Spring وPostgreSQL، وفيه طبقات لعقد API وقواعد الأعمال وقاعدة البيانات. هننتقل من العملية للقرار، ونشوف حل نقل خمسة مية وحدة بتكلفة 3,100 جنيه بدل 6,000. هنوضح نتايج العرض المثبتة وحدود الـMock والبيانات التاريخية.»

**3 دقائق.** «أول قصة هي طلب 80 من رصيد 120. المبيعات تحجز، فيفضل 40 متاح. المخزن يجهّز خمسين، ومنسق التوصيل يرسلهم لخطة تعيين وسعة متحقق منها. هنا مخزون تحت اليد يبقى 70 ومحجوز 30، ولسه المتاح 40. اختبرنا إعادة الإرسال وطلع قيد مخزون واحد. الفاتورة تتمنع لغاية ما السائق يسجل إثباته. بعده 1,000 جنيه فاتورة و1,200 قبض، خصصنا ألف وبقي 200 unapplied، وبعد إرجاع 3 رجعت تكلفة 36 وظهر ائتمان بيع 60. تقنيًا الـController يحدد المسار والـService تنفذ القاعدة في transaction والـRepository يطابق محفوظات القاعدة. OOP عندنا مثلاً `LinearSolver`؛ الاستدعاء من الخدمة على عقد، والتنفيذ ممكن يبقى OjAlgoSolver أو fixture للاختبار. والصلاحية دوْر ونطاق وتعيين، مش شريط القائمة. في الذكاء المالي نقارن ديسمبر على مستوى الشركة: 25,922 billed، و25,631 net بعد الائتمان، ومساهمة 14,838 لسطور مغطاة. بعد كده هوري OR: هدف، سقوف مصدر، طلب مساواة، ونتيجة بدليل. EOQ بالجذر منفصل عن solver. الـAI يشرح حقائق من Java بصلاحيتها، والبيئة الأكاديمية Mock وتعمل بالبيانات الاصطناعية. قبول النسخة ده مثبت للسيناريو المعروض، وحدود تاريخ الفواتير ال legacy مذكورة في تقرير القبول.»

### 24.2 نص العرض من أول شاشة لآخر سؤال

| الزمن المرن | جملة الانتقال وما تظهره |
|---|---|
| 0:00–0:45 | «قبل التقنية: إيه اللي بيحصل لما البضاعة توصل وتتباع؟» افتح Dashboard كمدير، وحدد period. أشر إلى قراءة مستند موجود |
| 0:45–1:35 | «اعتماد الطلب سبب إداري، والترحيل أثر فعلي.» افتح PO وGR وStock Health، واشرح أرقام 100→120. «لو سألتوا مين اعتمد، Audit بيحتفظ بالفاعل.» |
| 1:35–2:35 | «الـ40 اللي متاحة فضلت 40 بعد خروج 50 من المحجوز.» اذهب Sales ثم Fulfilment ثم Delivery. وضّح الـ409 والحارس أثناء ظهور خطة التسليم ومستند البيع |
| 2:35–3:20 | «دلوقتي بقى في حق لإصدار الفاتورة.» اعرض Preview وPDF، ثم حالة الدفعة/الإرجاع. اذكر أن PDF يقرأ Snapshot بأرقام معتمدة وحفظ الهوية التاريخية |
| 3:20–4:20 | «نفس الصفقة لها أثر تشغيلي وأثر مالي. لازم نثبت تعريف كل رقم.» افتح BI وProfitability، قارن 25,922 و25,631 و14,838 بالنطاق الصحيح |
| 4:20–5:35 | «بعد ما عرفنا اللي حصل، هنختار إيه لو نوزّع 500؟» اعرض المعادلة قبل Solve، ثم التعويض، وعدّل تكلفة قدامهم لشرح تحديث الصياغة. انتقل EOQ بتمييز الجذر |
| 5:35–6:20 | «لو المدير هو اللي حدد التغيير، What-If يحسب النتيجة، والـAssistant يشرح أدلة متاحة.» اعرض سيناريو محفوظ وسؤال الإنجليزي المدعوم |
| 6:20–7:00 | «فين OOP وهندسة البرمجيات؟» افتح عقد `LinearSolver` وحارس `JwtAuthenticationFilter`، ثم اعرض صورة workflow والـtests وrestart من القبول |

**خاتمة.** «أقوى إنجاز إننا وصلنا بين المستندات والقواعد والاختبارات في مسار قابل للإعادة. وضحنا أرقامًا متسقة تحت نفس التعريف، وسهّلنا مراجعة المعادلة قبل الحل وإعادة تفسير النتيجة بعده.» عند سؤال خارج النطاق: «الجزء ده مؤجل في النسخة الأكاديمية، واللي اتثبت هو كذا.» إذا الدليل limited: «ده موجود في الشفرة أو عنده Mock، والدليل اللي أقدر أعرضه اختبار كذا». خلِّي مقطع Backup Screenshot جاهز من أدلة القبول بدل كتابة قيود جديدة في العرض.

<a id="ch25"></a>
## 25. المراجعة النهائية والمعجم

### 25.1 ورقة مذاكرة سريعة

1. اربط PO → GR → stock → reserve → Pack → Dispatch → Proof → invoice → settlement → return. كرر أرقام 120/80/40 ثم 70/30/40 وماذا يعني كل رقم.
2. اقرأ `GoodsReceiptController` و`InventoryValuation` و`LinearSolver` و`OptimizationService` و`JwtAuthenticationFilter`. اشرح مسار HTTP وسبب فصل DTO.
3. اكتب $A=Q-R$، $u′=(V+qc)/(Q+q)$، $AR=billed−allocations−applied credits$، و$PV=FV/(1+r)^t$. راجع $3,100$ و$2,900$ والـEOQ $1,000$ و$2,000$.
4. اذكر 529 = 366 + 163. افصل 25,922 Header و25,631 Net و22,140 Lines، و14,838 contribution بعد 7,302 COGS على السطور.
5. الصلاحية في backend تساوي Role وScope وحالة وموافقة مستقلة عند اللزوم. الـSnapshot وidempotency والقفل والـaudit أدوات مختلفة. ACL للواجهة وحده ليس الضابط.
6. افتح مسارات `/api/v1/optimization/solve`، `/api/v1/delivery-plans/{id}/dispatch`، `/api/v1/invoices/{id}/document`، `/auth/refresh`، `/api/v1/analytics/intelligence`، وافهم أسئلة 400 و401 و403 و404 و409.
7. التوثيق الموثوق: آخر قبول وأثر backup وChrome. ميّز وضع Mock والموديلات المؤجلة وفجوات fixture، ومتى يُذكر GO العرض.

### 25.2 قاموس English–Arabic

| English | معنى مذاكرة | English | معنى مذاكرة |
|---|---|---|---|
| ERP | تخطيط موارد المؤسسة | SKU | كود صنف قابل للتداول |
| Procurement | تدبير الشراء | Purchase Order | أمر شراء |
| Goods Receipt | مستند استلام | Posting | ترحيل/إثبات أثر |
| On-hand | فعلي تحت اليد | Available | متاح بعد الحجز |
| Reserved | رصيد مخصص لطلب | In-transit | عهدة أثناء النقل |
| Picking/Packing | جمع وتغليف | Dispatch | إرسال بعد إخراج البضاعة |
| Fulfilment | تنفيذ كمية البيع | Proof of Delivery | إثبات التسليم |
| Invoice | مطالبة بيع | Payment | قبض |
| Allocation | تخصيص قبض أو ائتمان لمستحق | Receivable | ذمة مستحقة للشركة |
| Due date | تاريخ الاستحقاق | Aging | توزيع المستحق حسب مدة التأخير |
| Unapplied cash | قبض غير مخصص | Credit note | إشعار ائتماني |
| Credit limit | حد ائتماني | Credit exposure | انكشاف ائتماني قائم |
| COGS | تكلفة البضاعة المباعة | Gross Contribution | مساهمة قبل بعض التكاليف الأوسع |
| Valuation | تقييم دفترى | WAC | متوسط تكلفة مرجح |
| Scope | نطاق المورد/الموقع | Ownership | ملكية السجل |
| Authentication | إثبات الجلسة والهوية | Authorization | منح حق التعامل |
| JWT | رمز موقّع | RBAC | صلاحيات مبنية على الأدوار |
| CORS | ضبط منشأ الطلب للمتصفح | OTP | رمز استخدام مؤقت |
| Controller | سطح عقد HTTP | Service | تنفيذ سياسة الأعمال |
| DTO | شكل بيانات منقول | Repository | واجهة/طبقة حفظ واستعلام |
| Class/Object | تعريف نوع/كائن منه | Field/Method | خانة حالة/عملية |
| Abstraction | تجريد عقد مهم | Encapsulation | تغليف الحالة والتحكم بتعديلها |
| Inheritance | وراثة من فئة | Realization | تحقيق عقد واجهة |
| Polymorphism | تشغيل سلوك حسب نوع فعلي | Immutability | ثبات ما بعد الإنشاء وفق العقد |
| Dependency Injection | تسليم الاعتماد من الخارج | Facade | واجهة مبسطة لعبور حدود وحدة |
| Snapshot | لقطة نقطة زمنية | Audit | أثر مساءلة |
| Lock/Rollback | قفل/تراجع معاملة | Idempotency | منع تكرار الأثر لنفس الأمر |
| Constraint | قيد | Objective | المعيار المطلوب تحسينه |
| Feasible | يحقق القيود | Optimal | أفضل حل ممكن |
| Slack | سعة أو مسافة قيد متبقية | Baseline | وضع مرجعي للمقارنة |
| EOQ | حجم طلب اقتصادي | NPV/PV/FV | صافي القيمة الحالية/الحالية/المستقبلية |
| What-If | تحليل بدائل بالفرضيات | BI | تجميع وتفسير حقائق تشغيلية |
| LLM | نموذج لغوي كبير | Grounding | إسناد الإجابة لحقائق |
| Mock | بديل تجريبي مضبوط | Fixture | بيانات اختبار منظمة |
| End-to-End | اختبار مسار من أول لآخر خطوة | Regression | تحقق من سلوك سابق بعد تغير |
| Acceptance | تحقق موجه لقبول متطلبات | Migration | تغيير بنية بيانات مقيّد بإصدار |

### 25.3 اختبر نفسك قبل العرض

- [ ] أقدر أرسم سير الشراء والبيع وUML class صغير للـsolver وأحدد interface realization.
- [ ] أقدر أفسر 409 القديمة وسبب إثبات تسليم قبل Billing، وأفرق proof عن dispatch.
- [ ] أقدر أحسب مثال النقل وEOQ من الصفر، وأحدد القيد المساوي للطلب.
- [ ] أقدر أبرر رصيد 163 وأفسر النطاق المختلف في مساهمة ديسمبر.
- [ ] أقدر أوصل بين PreAuthorize وwarehouse assignment وrecord ownership وإلغاء الجلسة.
- [ ] عندي مسار قراءة فقط للعرض وبديل من الأدلة الموثقة إن الويب توقف.
- [ ] أقدر أقول «متحقق»، أو «ده Mock»، أو «ده مؤجل»، وأعرف الدليل المناسب لكل إجابة.

لو الوقت قصير: ابدأ 4 ثم 5 ثم 9 ثم 16 ثم 17، راجع مقطع القبول في 20 ثم قل نص 30 ثانية من 24 بصوتك. في المراجعة الواسعة أكمل 3 و6 و10 و13 و19، وبعدها اطلب من زميلك يسألك ثلاثة أسئلة متابعة. معيار النجاح إنك تقدر تربط سلوكًا ظاهرًا بقاعدة ودليل وتشرح الحد الذي يقف عنده.


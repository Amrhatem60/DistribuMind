Team Git Workflow
1. استلم الـ Task
   
   اعرف المطلوب منك بالضبط، والـ Requirements والـ Acceptance Criteria.
2. افتح المشروع
   
   افتح فولدر المشروع باستخدام VS Code أو IDE، وشغّل Claude Code من داخله.
3. حدّث نسخة المشروع
   git switch main
   git pull origin main
4. اعمل Branch جديد للـ Task
   
   مثال لو شغال على Login:
   git switch -c feature/login
5. افتح Claude Code
   claude
   
   
   ابعتله الـ Prompt الموحد الموجود تحت، مع تفاصيل المهمة.
6. راجع خطة Claude
   
   متخليهوش يكتب كود قبل ما يعرض عليك خطة التنفيذ والملفات اللي هيعدلها وتوافق عليها.
7. نفّذ واختبر
   
   راجع الكود وشغّل الاختبارات المطلوبة، واتأكد إن المهمة شغالة.
8. اعمل Commit
   git add .
   git commit -m "feat: implement login"
9. ارفع الـ Branch
   git push -u origin feature/login
10. افتح Pull Request
    
    على GitHub، اختار main كـ Base، واطلب مراجعة الكود قبل الـ Merge.



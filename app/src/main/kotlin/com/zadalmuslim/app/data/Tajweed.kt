package com.zadalmuslim.app.data

/** One line of the legend: the letters that take its colour and how they are read. */
class TajweedRule(val name: String, val about: String, val ink: Int, val night: Int)

/**
 * The colours of the tajweed pages. tools/make_mushaf.py gives every coloured letter its place in
 * this list, so the order is part of the file format.
 */
object Tajweed {
    val rules = listOf(
        TajweedRule("مد لازم", "ست حركات", 0xFF8E1546.toInt(), 0xFFF28DB8.toInt()),
        TajweedRule("مد متصل أو منفصل", "أربع حركات أو خمس", 0xFFD4202C.toInt(), 0xFFFF6A63.toInt()),
        TajweedRule("مد عارض للسكون", "حركتان أو أربع أو ست عند الوقف", 0xFFD9600A.toInt(), 0xFFFFA24F.toInt()),
        TajweedRule("مد طبيعي", "حركتان، في الألف والواو والياء الصغيرة", 0xFFA97B00.toInt(), 0xFFF0CE5C.toInt()),
        TajweedRule("غنة وإخفاء", "حركتان", 0xFF23804C.toInt(), 0xFF62D190.toInt()),
        TajweedRule("قلقلة", "نبرة خفيفة عند سكون الحرف", 0xFF0B82C4.toInt(), 0xFF4FC4F8.toInt()),
        TajweedRule("راء مفخمة", "تُقرأ غليظة", 0xFF2B4FA8.toInt(), 0xFF93A9FF.toInt()),
        TajweedRule("إدغام وما لا يُلفظ", "حرف يُكتب ولا يُنطق", 0xFF878E8A.toInt(), 0xFF7E8B86.toInt()),
    )
}

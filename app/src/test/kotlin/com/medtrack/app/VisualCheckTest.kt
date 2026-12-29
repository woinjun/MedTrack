package com.medtrack.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import com.medtrack.database.*
import com.medtrack.data.*
import com.medtrack.feature.main.*
import com.medtrack.designsystem.MedTrackTheme
import com.medtrack.model.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth
import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File

@Config(sdk=[35],qualifiers="zh-rCN-w390dp-h810dp-xhdpi",application=android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class VisualCheckTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    @Test fun preview(){
        val db=Room.inMemoryDatabaseBuilder(ui.activity,MedTrackDatabase::class.java).build()
        val contacts=ContactRepository(db)
        val sales=SalesRepository(db)
        val finance=FinanceRepository(db)
        val m=YearMonth.now()
        try {
            runBlocking {
                val p=Product(name="产品 A")
                sales.product(p)
                sales.target(m,"盒",1600000)
                listOf("明湖医院","南山医院","青禾医院","江湾医院").forEachIndexed {i,name->
                    val h=DirectoryItem(kind=Kind.HOSPITAL,name=name)
                    val c=Customer(name=listOf("林悦","王晓","李晴","孙晓")[i],hospital=h.id)
                    contacts.saveItem(h);contacts.save(c,emptyMap(),false)
                    sales.record(SaleInput(c.id,p.id,"default-4",m.toString(),true,listOf(500L,400L,260L,120L)[i]*1000))
                    val fee=Voucher(payment=false,customer=c.id,cents=320000,date=m.atDay(1).toString(),month=m.toString(),category="讲课费",basis="示例合同",description="示例会议")
                    finance.save(fee)
                    val pay=Voucher(payment=true,customer=c.id,cents=240000,date=m.atDay(1).toString(),month=m.toString(),category="现金",basis="示例合同")
                    finance.save(pay,fee.id,pay.cents)
                }
            }
            ui.setContent {MedTrackTheme(ThemeMode.LIGHT){MedTrackApp(MainState(loaded=true),{},contacts,sales,finance)}}
            fun shot(name:String){
                ui.waitForIdle()
                ui.runOnIdle {
                    val view=ui.activity.window.decorView
                    val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
                    view.draw(Canvas(image))
                    File("build/preview/$name.png").apply {parentFile.mkdirs()}.outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
                    image.recycle()
                }
            }
            ui.waitUntil(12000){ui.onNodeWithText("80%").isDisplayed()}
            shot("home")
            ui.onNodeWithTag("tab_1").performClick()
            shot("sales")
            ui.onNodeWithTag("tab_2").performClick()
            shot("balance")
            ui.onNodeWithTag("settings").performClick()
            shot("settings")
        } finally {db.close()}
    }
}

package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import com.medtrack.database.Kind
import kotlinx.coroutines.*

@Composable
private fun RemovalOption(label:String,detail:String,checked:Boolean,enabled:Boolean,change:(Boolean)->Unit){
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(if(checked)colors.error.copy(.07f) else colors.surface,paperShape)
        .border(1.dp,if(checked)colors.error else colors.outlineVariant,paperShape)
        .toggleable(checked,enabled,Role.Checkbox,change).padding(horizontal=12.dp,vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Checkbox(checked,null,enabled=enabled,colors=CheckboxDefaults.colors(checkedColor=colors.error))
        Column(Modifier.weight(1f)){
            Text(label,fontWeight=FontWeight.SemiBold)
            if(detail.isNotEmpty())Caption(detail)
        }
    }
}

@Composable
internal fun RemovalSheet(repo:ContactRepository,id:String,name:String,terminal:Boolean,close:()->Unit,done:()->Unit){
    val d=LocalDesk.current
    val historical=remember(id){!terminal && d.doctors[id]?.archived==true}
    var request by remember(id){mutableStateOf(RemovalRequest(id,terminal,historical=historical))}
    var policy by remember(id){mutableStateOf(RemovalPolicy.KEEP)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    val target=request
    val plan by key(target){produceState<RemovalPlan?>(null){
        try{value=repo.previewRemoval(target)}
        catch(e:CancellationException){throw e}
        catch(_:Exception){error="无法核对当前档案，请关闭后重试"}
    }}
    fun select(next:RemovalRequest){policy=RemovalPolicy.KEEP;request=next}
    Sheet(if(historical)"处理历史余额 · "+name else "删除「"+name+"」？",{if(!busy)close()}){
        val p=plan
        if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
        else if(p==null)LinearProgressIndicator(Modifier.fillMaxWidth())
        else {
            val wipe=policy==RemovalPolicy.DELETE
            val clear=policy==RemovalPolicy.CLEAR
            val money=p.impacts.filter {(it.balances[id]?:0L)!=0L}
            Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                if(p.site?.kind==Kind.HOSPITAL){
                    Caption("未勾选的档案将保留并解除关联。共用药店只解除与本院的关联。")
                    if(p.people.isNotEmpty())RemovalOption("同时删除关联客户（"+p.people.size+" 位）",
                        p.people.joinToString("、",limit=5){it.name},target.customers,!busy){select(target.copy(customers=it))}
                    if(p.exclusive.isNotEmpty())RemovalOption("同时删除关联药店（"+p.exclusive.size+" 家）",
                        p.exclusive.joinToString("、",limit=5){it.name},target.stores,!busy){select(target.copy(stores=it))}
                }
                if(!terminal && money.isNotEmpty())RemovalOption("清零未兑现及超兑余额","按产品记入余额调整，保留流水，不产生公司支出",clear,!busy){
                    policy=if(it)RemovalPolicy.CLEAR else RemovalPolicy.KEEP
                }
                if(!historical && p.count>0)RemovalOption("同时删除关联记录（"+p.count+" 笔）",
                    "所有产品 · 纯销 "+p.sales.size+" · 进货 "+p.orders.size+" · 账款 "+p.bills.size,wipe,!busy){
                    policy=if(it)RemovalPolicy.DELETE else RemovalPolicy.KEEP
                }
                if(!historical && !wipe && !clear)Caption("只移除档案，历史流水和余额保留。")
                if(wipe){
                    Text("关联流水将永久删除，含留档记录。重新计算业绩、预计库存与费用，保留实际盘点。",color=MaterialTheme.colorScheme.error)
                    if(p.bills.any {it.recipient!=null})Text("转账将整笔删除，双方余额都会变化。",color=MaterialTheme.colorScheme.error)
                }
                for(impact in p.impacts){
                    val changes=impact.balances.filter {(key,n)->if(wipe)impact.remaining[key]!=n else key==id && n!=0L}
                    if(changes.isNotEmpty() || wipe && impact.companyDelta!=0L){
                        Text(impact.product.full,fontWeight=FontWeight.Bold)
                        for((key,n) in changes){
                            val next=if(wipe)impact.remaining.getValue(key) else if(clear)0L else n
                            Caption(d.name(key)+"  "+balanceText(n)+" → "+balanceText(next))
                        }
                        if(wipe && impact.companyDelta!=0L)Caption("公司余额变化  "+(if(impact.companyDelta>0)"+" else "")+displayMoney(impact.companyDelta))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                OutlinedButton(close,Modifier.weight(1f),enabled=!busy){Text("取消")}
                Button({
                    if(!busy){
                        busy=true
                        scope.launch {
                            try {repo.applyRemoval(p,policy);done()}
                            catch(e:CancellationException){throw e}
                            catch(e:Exception){error=(e as? IllegalArgumentException)?.message?:"删除失败，未更改数据"}
                            finally {busy=false}
                        }
                    }
                },Modifier.weight(1f),enabled=!busy && (!historical || clear),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){
                    Text(if(historical)"确认清零" else if(wipe)"删除及清理流水" else if(clear)"删除并清零" else "确认删除")
                }
            }
        }
    }
}

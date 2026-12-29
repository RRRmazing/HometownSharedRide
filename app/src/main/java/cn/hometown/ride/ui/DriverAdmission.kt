package cn.hometown.ride.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.hometown.ride.data.User

@Composable fun DriverJoinEntry(user:User, open:()->Unit) {
    Surface(onClick=open,color=BrandSoft,shape=RoundedCornerShape(RideShape.field),modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)) {
        Row(Modifier.padding(20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Outlined.DirectionsCar,null,Modifier.size(44.dp),tint=Brand)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("成为顺风车车主",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                Text(if(user.driver_status=="pending")"申请审核中 · 查看进度" else "顺路同行，分享空座",style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
            }
            Icon(Icons.Outlined.ChevronRight,"申请成为车主",tint=Brand)
        }
    }
}

@Composable fun DriverAdmissionPage(user:User,busy:Boolean,back:()->Unit,submit:(String,String)->Unit) {
    var editing by rememberSaveable {mutableStateOf(false)}
    var vehicle by rememberSaveable(user.id) {mutableStateOf(user.vehicle)}
    var evidence by rememberSaveable(user.id) {mutableStateOf(user.vehicle_evidence)}
    var acknowledged by rememberSaveable {mutableStateOf(false)}
    BackHandler(enabled=editing) {editing=false}
    val pending=user.driver_status=="pending"
    LaunchedEffect(pending) {if(pending)editing=false}
    Column(Modifier.fillMaxSize().background(Canvas).imePadding()) {
        PageBar(if(editing)"填写车主资料" else "成为顺风车车主",{if(editing)editing=false else back()})
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(24.dp)) {
            if(!editing) {
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Canvas,BrandSoft,Canvas))).padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(if(pending)"你的车主申请已提交" else "回家的路，一起走",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                    Text(if(pending)"审核通过前，仍使用乘客身份" else "有车有空座，就带上顺路的乡亲",color=TextSecondary)
                    Box(Modifier.fillMaxWidth().height(132.dp),contentAlignment=Alignment.Center) {
                        Icon(Icons.Outlined.DirectionsCar,null,Modifier.size(124.dp),tint=Brand)
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                        JoinBenefit("顺路同行",Icons.Outlined.Route)
                        JoinBenefit("自主安排",Icons.Outlined.Schedule)
                        JoinBenefit("熟人认识",Icons.Outlined.PeopleOutline)
                    }
                }
                Column(Modifier.padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
                    Text(if(pending)"申请进度" else "三步成为车主",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    AdmissionStep("01","填写车辆资料",if(pending)"已提交车辆与核查说明" else "车型、颜色及车辆核查方式",pending)
                    AdmissionStep("02","提供认识依据","由已通过准入的车主提供认识依据",false)
                    AdmissionStep("03","管理员核查","核查通过后，开通车主身份",false)
                    if(pending) {
                        HorizontalDivider(color=Border)
                        Text(user.vehicle,style=MaterialTheme.typography.bodyLarge)
                        Text("认识依据与车辆资料由管理员核查",color=TextSecondary)
                    }
                    if(user.driver_status=="rejected") Text("上次申请未通过，请核对资料后重新提交。",color=MaterialTheme.colorScheme.error)
                }
            } else {
                Column(Modifier.padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
                    Text("先认识你的爱车",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                    Text("车辆资料",style=MaterialTheme.typography.titleMedium)
                    Field("车型、颜色、车牌部分信息",vehicle,{vehicle=it.take(200)},lines=2)
                    Text("车辆核查",style=MaterialTheme.typography.titleMedium)
                    Field("如何向管理员出示人车关系资料",evidence,{evidence=it.take(1000)},lines=4)
                    Text("请与管理员约定出示方式，勿在此填写完整证件号码。",style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
                    Row(verticalAlignment=Alignment.Top) {
                        Checkbox(checked=acknowledged,onCheckedChange={acknowledged=it})
                        Text("我确认资料真实。审核通过后账号转为车主，提交前需先处理完活动乘客需求和乘车安排。",Modifier.padding(top=12.dp),style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Surface(color=CardSurface) {
            ActionButton(onClick={if(editing)submit(vehicle.trim(),evidence.trim())else editing=true},
                enabled=!busy && !pending && (!editing || (vehicle.trim().length>=2 && evidence.trim().length>=5 && acknowledged)),
                modifier=Modifier.fillMaxWidth().padding(20.dp).heightIn(min=52.dp)) {
                Text(if(pending)"申请审核中" else if(editing)"提交车主申请" else if(user.driver_status=="rejected")"修改资料，重新申请" else "立即申请成为车主")
            }
        }
    }
}

@Composable private fun JoinBenefit(text:String,icon:androidx.compose.ui.graphics.vector.ImageVector) {
    Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Icon(icon,null,tint=Brand);Text(text,style=MaterialTheme.typography.labelLarge)
    }
}
@Composable private fun AdmissionStep(number:String,title:String,detail:String,done:Boolean) {
    Row(horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.Top) {
        Surface(color=if(done)MintSoft else BrandSoft,shape=RoundedCornerShape(12.dp)) {
            Text(if(done)"✓"else number,Modifier.padding(12.dp),color=if(done)Success else Brand,fontWeight=FontWeight.Bold)
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(title,style=MaterialTheme.typography.titleMedium);Text(detail,style=MaterialTheme.typography.bodyMedium,color=TextSecondary)
        }
    }
}


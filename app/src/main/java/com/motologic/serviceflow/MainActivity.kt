package com.motologic.serviceflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.motologic.serviceflow.ui.history.HistoryViewModel
import com.motologic.serviceflow.ui.inventory.InventoryViewModel
import com.motologic.serviceflow.ui.navigation.MotoLogicNavGraph
import com.motologic.serviceflow.ui.pos.PosViewModel
import com.motologic.serviceflow.ui.session.SessionViewModel
import com.motologic.serviceflow.ui.theme.MotoLogicTheme
import com.motologic.serviceflow.ui.workorder.WorkOrderViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MotoLogicTheme {
                val sessionViewModel: SessionViewModel = viewModel(factory = SessionViewModel.Factory)
                val inventoryViewModel: InventoryViewModel = viewModel(factory = InventoryViewModel.Factory)
                val posViewModel: PosViewModel = viewModel(factory = PosViewModel.Factory)
                val historyViewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory)
                val workOrderViewModel: WorkOrderViewModel = viewModel(factory = WorkOrderViewModel.Factory)
                MotoLogicNavGraph(
                    sessionViewModel = sessionViewModel,
                    inventoryViewModel = inventoryViewModel,
                    posViewModel = posViewModel,
                    historyViewModel = historyViewModel,
                    workOrderViewModel = workOrderViewModel,
                )
            }
        }
    }
}

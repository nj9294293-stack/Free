package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.data.local.AppDatabase
import com.example.data.repository.LoanRepository
import com.example.ui.screens.LoanDashboardScreen
import com.example.ui.theme.EmiLedgerTheme
import com.example.ui.viewmodel.LoanTrackerViewModel
import com.example.ui.viewmodel.LoanTrackerViewModelFactory

class MainActivity : ComponentActivity() {

    private val viewModel: LoanTrackerViewModel by viewModels {
        val database = AppDatabase.getInstance(applicationContext)
        val repository = LoanRepository(database.loanDao())
        LoanTrackerViewModelFactory(repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EmiLedgerTheme {
                LoanDashboardScreen(viewModel = viewModel)
            }
        }
    }
}

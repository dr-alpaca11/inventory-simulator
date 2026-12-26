package com.jialicailan.app

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jialicailan.app.databinding.ActivityCartBinding
import com.jialicailan.app.databinding.ItemCartCardBinding
import com.jialicailan.app.model.AppConstants
import com.jialicailan.app.model.ShoppingItem
import com.jialicailan.app.ui.ItemEditorDialog
import com.jialicailan.app.ui.UiKit

/**
 * 极致清爽版「今日购物清单」：
 * - 无顶部多余按钮与任何提示语
 * - 每行只留「物品名  数量单位」+ 唯一大按钮「买好了」（点一下即移出清单并同步全家）
 */
class CartActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCartBinding
    private val app: JiaLiApp get() = application as JiaLiApp
    private val storeListener: () -> Unit = { renderScreen() }
    private lateinit var adapter: MinimalCartAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCartBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnBottomAdd.setOnClickListener {
            ItemEditorDialog.show(this, app) { renderScreen() }
        }

        adapter = MinimalCartAdapter()
        binding.rvCart.layoutManager = LinearLayoutManager(this)
        binding.rvCart.itemAnimator = null
        binding.rvCart.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        app.store.addListener(storeListener)
        renderScreen()
    }

    override fun onPause() {
        super.onPause()
        app.store.removeListener(storeListener)
    }

    private fun renderScreen() {
        val scale = app.prefs.fontScale
        val isBuyer = app.prefs.isSimpleBuyer
        binding.tvHeaderTitle.text = if (isBuyer) "今天要买" else "今日购物清单"
        UiKit.setScaledSp(binding.tvHeaderTitle, 22f, scale)
        UiKit.setScaledSp(binding.btnBack, 18f, scale)
        UiKit.setScaledSp(binding.btnBottomAdd, 18f, scale)

        val items = app.store.getState().activeItems().filter { !it.bought }
        adapter.submit(items)
    }

    private inner class MinimalCartAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private var items: List<ShoppingItem> = emptyList()

        fun submit(newItems: List<ShoppingItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = if (items.isEmpty()) 0 else 1
        override fun getItemCount(): Int = if (items.isEmpty()) 1 else items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == 1) {
                ItemVH(ItemCartCardBinding.inflate(inf, parent, false))
            } else {
                EmptyVH(LinearLayout(parent.context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                })
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val scale = app.prefs.fontScale
            if (holder is EmptyVH) {
                holder.box.removeAllViews()
                val card = LinearLayout(this@CartActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = UiKit.roundedBox(this@CartActivity, Color.WHITE, Color.parseColor("#CBD5E1"), 1.5f, 8f)
                    setPadding(UiKit.dp(this@CartActivity, 20f), UiKit.dp(this@CartActivity, 32f), UiKit.dp(this@CartActivity, 20f), UiKit.dp(this@CartActivity, 30f))
                }
                card.addView(TextView(this@CartActivity).apply {
                    text = "今天要买的都买好啦"
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#111418"))
                    setTypeface(null, Typeface.BOLD)
                    UiKit.setScaledSp(this, 21f, scale)
                })
                holder.box.addView(card)
                return
            }

            val item = items[position]
            val b = (holder as ItemVH).b
            b.tvCartName.text = item.name
            UiKit.setScaledSp(b.tvCartName, 23f, scale)

            b.tvCartQty.text = "${AppConstants.formatQty(item.qty)}${item.unit}"
            UiKit.setScaledSp(b.tvCartQty, 20f, scale)
            b.tvCartQty.background = UiKit.roundedBox(
                this@CartActivity,
                Color.parseColor("#E8F5E9"),
                Color.parseColor("#A5D6A7"),
                1f, 6f
            )

            UiKit.setScaledSp(b.btnBoughtDone, 17.5f, scale)
            b.btnBoughtDone.setOnClickListener {
                app.store.markBoughtAndRemove(item.id)
                app.syncManager.triggerImmediateSync()
                Toast.makeText(this@CartActivity, "✓ ${item.name} 买好了", Toast.LENGTH_SHORT).show()
            }

            // 点左侧名称或数量仍可安静修改数量/单位，界面不放多余按钮
            b.itemInfoArea.setOnClickListener {
                ItemEditorDialog.show(this@CartActivity, app, existingItem = item)
            }
        }
    }

    private class ItemVH(val b: ItemCartCardBinding) : RecyclerView.ViewHolder(b.root)
    private class EmptyVH(val box: LinearLayout) : RecyclerView.ViewHolder(box)
}

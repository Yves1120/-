<template>
	<!-- 整体布局 -->
	<view class="page-container">
		<!-- 顶部导航栏 -->
		<view class="header">
			<view class="header-content">
				<view class="header-left">
					<view class="header-title">智能设备监控</view>
					<view class="header-subtitle">实时监测 · 智能控制</view>
				</view>
				<view class="header-right">
					<view class="status-badge">
						<view class="status-dot-large active"></view>
						<text class="status-text">在线</text>
					</view>
				</view>
			</view>
		</view>

		<!-- 内容区域 -->
		<scroll-view class="content" scroll-y>
			<!-- 数据概览卡片 -->
			<view class="overview-card">
				<view class="overview-header">
					<text class="overview-title">实时数据</text>
					<view class="status-dot active"></view>
				</view>
				<view class="overview-grid">
					<!-- 温度 -->
					<view class="overview-item">
						<view class="item-icon temp-icon">
							<image src="../../static/temp.png" mode="aspectFit" />
						</view>
						<view class="item-info">
							<text class="item-value">{{temp}}<text class="unit">℃</text></text>
							<text class="item-label">温度</text>
						</view>
					</view>
					<!-- 体温 -->
					<view class="overview-item">
						<view class="item-icon body-icon">
							<image src="../../static/temp.png" mode="aspectFit" />
						</view>
						<view class="item-info">
							<text class="item-value">{{body_temp}}<text class="unit">℃</text></text>
							<text class="item-label">体温</text>
						</view>
					</view>
					<!-- 湿度 -->
					<view class="overview-item">
						<view class="item-icon humi-icon">
							<image src="../../static/humi.png" mode="aspectFit" />
						</view>
						<view class="item-info">
							<text class="item-value">{{humi}}<text class="unit">%</text></text>
							<text class="item-label">湿度</text>
						</view>
					</view>
					<!-- 烟雾 -->
					<view class="overview-item">
						<view class="item-icon smog-icon">
							<image src="../../static/smog.png" mode="aspectFit" />
						</view>
						<view class="item-info">
							<text class="item-value">{{smog}}<text class="unit">V</text></text>
							<text class="item-label">烟雾</text>
						</view>
					</view>
				</view>
			</view>

			<!-- 设备控制区域 -->
			<view class="control-section">
				<view class="section-header">
					<text class="section-title">设备控制</text>
				</view>
				
				<view class="control-grid">
					<!-- 风扇控制 -->
					<view class="control-card">
						<view class="control-header">
							<view class="control-icon fan-icon">
								<image src="../../static/fan.png" mode="aspectFit" />
							</view>
							<text class="control-name">风扇</text>
						</view>
						<view class="control-body">
							<switch :checked="fan" @change="onFanSwitch" color="#4CAF50" class="control-switch" />
						</view>
					</view>

					<!-- 蜂鸣器控制 -->
					<view class="control-card">
						<view class="control-header">
							<view class="control-icon beep-icon">
								<image src="../../static/fan.png" mode="aspectFit" />
							</view>
							<text class="control-name">蜂鸣器</text>
						</view>
						<view class="control-body">
							<switch :checked="beep" @change="onBeepSwitch" color="#FF9800" class="control-switch" />
						</view>
					</view>
				</view>
			</view>

			<!-- 数据分析模块 -->
			<view class="analysis-section">
				<view class="section-header">
					<text class="section-title">数据解析</text>
				</view>
				
				<view class="analysis-card">
					<view class="analysis-grid">
						<view class="analysis-item" :class="analysisResult.tempLevel">
							<view class="analysis-icon">🌡️</view>
							<view class="analysis-content">
								<text class="analysis-title">温度状态</text>
								<text class="analysis-desc">{{analysisResult.tempStatus}}</text>
							</view>
							<view class="analysis-arrow">›</view>
						</view>
						
						<view class="analysis-item" :class="analysisResult.humiLevel">
							<view class="analysis-icon">💧</view>
							<view class="analysis-content">
								<text class="analysis-title">湿度状态</text>
								<text class="analysis-desc">{{analysisResult.humiStatus}}</text>
							</view>
							<view class="analysis-arrow">›</view>
						</view>
						
						<view class="analysis-item" :class="analysisResult.smogLevel">
							<view class="analysis-icon">⚠️</view>
							<view class="analysis-content">
								<text class="analysis-title">烟雾检测</text>
								<text class="analysis-desc">{{analysisResult.smogStatus}}</text>
							</view>
							<view class="analysis-arrow">›</view>
						</view>
						
						<view class="analysis-item" :class="analysisResult.bodyLevel">
							<view class="analysis-icon">❤️</view>
							<view class="analysis-content">
								<text class="analysis-title">体温监测</text>
								<text class="analysis-desc">{{analysisResult.bodyStatus}}</text>
							</view>
							<view class="analysis-arrow">›</view>
						</view>
					</view>
					
					<view class="analysis-summary">
						<view class="summary-icon">{{analysisResult.overallIcon}}</view>
						<view class="summary-text">
							<text class="summary-title">{{analysisResult.overallStatus}}</text>
							<text class="summary-desc">{{analysisResult.overallDesc}}</text>
						</view>
					</view>
				</view>
			</view>

			<!-- 参数调节区域 -->
			<view class="slider-section">
				<view class="section-header">
					<text class="section-title">参数调节</text>
				</view>

				<!-- 烟雾阈值 -->
				<view class="slider-card">
					<view class="slider-header">
						<text class="slider-label">烟雾阈值</text>
						<text class="slider-value">{{smog_th}} V</text>
					</view>
					<view class="slider-wrapper">
						<slider 
							:value="smog_th" 
							@change="sliderChangeSmogTh($event, 'slider1')" 
							min="0" 
							max="5" 
							step="0.01"
							block-size="24" 
							show-value 
							activeColor="#E91E63"
							backgroundColor="#ECEFF1"
						/>
					</view>
				</view>

				<!-- 风扇调速 -->
				<view class="slider-card">
					<view class="slider-header">
						<text class="slider-label">风扇调速</text>
						<text class="slider-value">{{fan_adj}} %</text>
					</view>
					<view class="slider-wrapper">
						<slider 
							:value="fan_adj" 
							@change="sliderChangeFan($event, 'slider2')" 
							min="0" 
							max="100" 
							step="1"
							block-size="24" 
							show-value 
							activeColor="#4CAF50"
							backgroundColor="#ECEFF1"
						/>
					</view>
				</view>
			</view>

			<!-- 底部安全距离 -->
			<view class="safe-bottom"></view>
		</scroll-view>
	</view>
</template>

<script>
	// 引入字符串处理函数
	import {
		stringify
	} from 'querystring';
	// 引入创建通用令牌函数
	const {
		createCommonToken
	} = require('@/key.js')
	
	// 产品ID和设备名称要替换成自己的
	const product_id = 'ri5OZ7o62K'
	const device_name = 'smart_baby'
	
	// Vue组件导出
	export default {
		// 数据部分
		data() {
			return {
				// 温度、湿度、台灯状态
				temp: '',
				body_temp: '',
				humi: '',
				smog: '',
				fan: false,
				fan_adj: 0,
				beep: false,
				// 接口请求token
				token: '',
				// 烟雾的阈值，初始化为0.3
				smog_th: 0.3,
				switch_flag: 0, //标记开关操作
			}
		},
		
		// 计算属性 - 数据分析结果
		computed: {
			analysisResult() {
				const temp = parseFloat(this.temp) || 0
				const humi = parseFloat(this.humi) || 0
				const smog = parseFloat(this.smog) || 0
				const bodyTemp = parseFloat(this.body_temp) || 0
				
				// 温度分析
				let tempStatus, tempLevel
				if (temp >= 0 && temp <= 15) {
					tempStatus = '温度过低，请注意保暖'
					tempLevel = 'level-warning'
				} else if (temp > 15 && temp <= 28) {
					tempStatus = '温度适宜，体感舒适'
					tempLevel = 'level-good'
				} else if (temp > 28 && temp <= 35) {
					tempStatus = '温度偏高，建议开启风扇'
					tempLevel = 'level-warning'
				} else if (temp > 35) {
					tempStatus = '温度过高，请注意降温'
					tempLevel = 'level-danger'
				} else {
					tempStatus = '等待数据...'
					tempLevel = 'level-default'
				}
				
				// 湿度分析
				let humiStatus, humiLevel
				if (humi >= 0 && humi <= 30) {
					humiStatus = '空气干燥，建议加湿'
					humiLevel = 'level-warning'
				} else if (humi > 30 && humi <= 60) {
					humiStatus = '湿度适中，体感舒适'
					humiLevel = 'level-good'
				} else if (humi > 60 && humi <= 80) {
					humiStatus = '湿度偏高，注意通风'
					humiLevel = 'level-warning'
				} else if (humi > 80) {
					humiStatus = '湿度太高，谨防潮湿'
					humiLevel = 'level-danger'
				} else {
					humiStatus = '等待数据...'
					humiLevel = 'level-default'
				}
				
				// 烟雾分析
				let smogStatus, smogLevel
				if (smog >= 0 && smog < this.smog_th) {
					smogStatus = '空气质量良好'
					smogLevel = 'level-good'
				} else if (smog >= this.smog_th && smog < this.smog_th * 2) {
					smogStatus = '检测到轻微烟雾'
					smogLevel = 'level-warning'
				} else if (smog >= this.smog_th * 2) {
					smogStatus = '⚠️ 烟雾超标！请检查安全'
					smogLevel = 'level-danger'
				} else {
					smogStatus = '等待数据...'
					smogLevel = 'level-default'
				}
				
				// 体温分析
				let bodyStatus, bodyLevel
				if (bodyTemp >= 36 && bodyTemp <= 37.2) {
					bodyStatus = '体温正常'
					bodyLevel = 'level-good'
				} else if (bodyTemp > 37.2 && bodyTemp <= 38) {
					bodyStatus = '轻微发热，请注意观察'
					bodyLevel = 'level-warning'
				} else if (bodyTemp > 38) {
					bodyStatus = '体温偏高，建议就医'
					bodyLevel = 'level-danger'
				} else {
					bodyStatus = '等待数据...'
					bodyLevel = 'level-default'
				}
				
				// 综合评估
				const levels = [tempLevel, humiLevel, smogLevel, bodyLevel]
				const dangerCount = levels.filter(l => l === 'level-danger').length
				const warningCount = levels.filter(l => l === 'level-warning').length
				
				let overallStatus, overallDesc, overallIcon
				if (dangerCount > 0) {
					overallStatus = '⚠️ 存在安全隐患'
					overallDesc = '检测到危险数据，请及时处理'
					overallIcon = '🚨'
				} else if (warningCount > 0) {
					overallStatus = '⚠️ 需要关注'
					overallDesc = '部分指标异常，请留意'
					overallIcon = '🔍'
				} else if (levels.every(l => l === 'level-good')) {
					overallStatus = '✅ 一切正常'
					overallDesc = '所有指标均在正常范围内'
					overallIcon = '😊'
				} else {
					overallStatus = '📊 数据加载中'
					overallDesc = '等待设备数据更新...'
					overallIcon = '⏳'
				}
				
				return {
					tempStatus,
					tempLevel,
					humiStatus,
					humiLevel,
					smogStatus,
					smogLevel,
					bodyStatus,
					bodyLevel,
					overallStatus,
					overallDesc,
					overallIcon
				}
			}
		},

		// 页面加载时执行的钩子函数
		onLoad() {
			// 初始化token
			const params = {
				author_key: '6PR0OvHc0NG060tH3BM6c+/lzDQdM1YIKDW+0fz/7tIvmkdnmbojw33oS5Pn2rQT',  //用户级秘钥
				version: '2022-05-01',
				user_id: '438373',  //用户ID
			}
			this.token = createCommonToken(params);
		},

		// 页面显示时执行的钩子函数
		onShow() {
			// 首次获取设备数据
			this.fetchDevData();
			// 定时（每3秒）获取设备数据
			setInterval(() => {
				this.fetchDevData();
			}, 3000)
		},

		// 方法部分
		methods: {
			// 获取设备数据的方法
			fetchDevData() {
				// 发送请求获取设备属性
				uni.request({
					url: 'https://iot-api.heclouds.com/thingmodel/query-device-property', // 仅为示例，并非真实接口地址。
					method: 'GET',
					data: {
						product_id: product_id,
						device_name: device_name
					},
					header: {
						'authorization': this.token // 自定义请求头信息
					},
					success: (res) => {
						console.log(res.data);
						console.log('----->'+res.data.data[0].time);

						const propertyMap = {}
						res.data.data.forEach((item) => {
							propertyMap[item.identifier] = item.value
						})

						this.temp = this.toNumber(propertyMap.temp, this.temp)
						this.body_temp = this.toNumber(propertyMap.body_temp, this.body_temp)
						this.humi = this.toNumber(propertyMap.humi, this.humi)
						this.smog = this.toNumber(propertyMap.smog, this.smog)
						this.smog_th = this.toNumber(propertyMap.smog_th, this.smog_th)
						this.fan_adj = this.toNumber(propertyMap.fan_adj, this.fan_adj)
						this.beep = this.toBoolean(propertyMap.beep, this.beep)

						if(this.switch_flag==1) this.switch_flag=0;
						else this.fan = this.toBoolean(propertyMap.fan, this.fan);
					}
				});
			},

			// 风扇开关切换的方法
			onFanSwitch(event) {
				console.log(event.detail.value);
				
				this.switch_flag = 1; //标记开关操作了
				
				let value = event.detail.value;
				value ? this.fan_adj = 100 : this.fan_adj = 0;
				
				// 发送请求更新设备属性
				uni.request({
					url: 'https://iot-api.heclouds.com/thingmodel/set-device-property', // 仅为示例，并非真实接口地址。
					method: 'POST',
					data: {
						product_id: product_id,
						device_name: device_name,
						params: {
							"fan": value
						}
					},
					header: {
						'authorization': this.token // 自定义请求头信息
					},
					success: () => {
						console.log('FAN ' + (value ? 'ON' : 'OFF') + ' !');
					}
				});
			},

			onBeepSwitch(event) {
				this.switch_flag = 1;
				let value = event.detail.value;
				uni.request({
					url: 'https://iot-api.heclouds.com/thingmodel/set-device-property',
					method: 'POST',
					data: {
						product_id: product_id,
						device_name: device_name,
						params: {
							"beep": value
						}
					},
					header: {
						'authorization': this.token
					},
					success: () => {
						console.log('BEEP ' + (value ? 'ON' : 'OFF') + ' !');
					}
				});
			},

			// 滑动条变化事件的方法
			sliderChangeSmogTh(e, id) {
				console.log('value 发生变化：' + e.detail.value) // 控制台打印信息，调试用
				let key_th = {}
				this.smog_th = e.detail.value
				// 更新温度阈值
				this.key_th = {
					smog_th: this.smog_th,
				}
				// 向后端发送设备属性更新请求
				uni.request({
					url: 'https://iot-api.heclouds.com/thingmodel/set-device-property', // 仅为示例，并非真实接口地址。
					method: 'POST',
					data: {
						product_id: product_id,
						device_name: device_name,
						params: this.key_th
					},
					header: {
						'authorization': this.token // 自定义请求头信息
					},
					// 请求成功，打印提示信息，主要用于调试，可自定义
					success: () => {
						console.log(this.key_th);
					}
				});
			},
			
			// 风扇调速
			sliderChangeFan(e, id) {
				console.log('value 发生变化：' + e.detail.value) // 控制台打印信息，调试用
				
				let key_th = {}
				this.fan_adj = e.detail.value
				// 更新温度阈值
				this.key_th = {
					fan_adj: this.fan_adj,
				}
				// 向后端发送设备属性更新请求
				uni.request({
					url: 'https://iot-api.heclouds.com/thingmodel/set-device-property', // 仅为示例，并非真实接口地址。
					method: 'POST',
					data: {
						product_id: product_id,
						device_name: device_name,
						params: this.key_th
					},
					header: {
						'authorization': this.token // 自定义请求头信息
					},
					// 请求成功，打印提示信息，主要用于调试，可自定义
					success: () => {
						console.log(this.key_th);
					}
				});
			},

			toBoolean(value, fallback) {
				if (value === true || value === false) return value
				if (value === 'true' || value === '1' || value === 1) return true
				if (value === 'false' || value === '0' || value === 0) return false
				return fallback
			},

			toNumber(value, fallback) {
				if (value === null || value === undefined || value === '') return fallback
				const parsed = Number(value)
				return Number.isNaN(parsed) ? fallback : parsed
			}
		}
	}
</script>


<style lang="scss">
	/* 整体页面容器 */
	.page-container {
		min-height: 100vh;
		width: 100%;
		background: linear-gradient(180deg, #667eea 0%, #764ba2 100%);
		box-sizing: border-box;
		margin: 0;
		padding: 0;
	}

	/* 顶部导航栏 */
	.header {
		padding: 80rpx 30rpx 25rpx;
		background: rgba(255, 255, 255, 0.1);
		backdrop-filter: blur(20rpx);
		
		.header-content {
			display: flex;
			justify-content: space-between;
			align-items: center;
		}
		
		.header-left {
			flex: 1;
		}
		
		.header-title {
			font-size: 44rpx;
			font-weight: 700;
			color: #fff;
			letter-spacing: 2rpx;
		}
		
		.header-subtitle {
			font-size: 24rpx;
			color: rgba(255, 255, 255, 0.8);
			margin-top: 8rpx;
		}
		
		.header-right {
			display: flex;
			align-items: center;
		}
		
		.status-badge {
			display: flex;
			align-items: center;
			background: rgba(255, 255, 255, 0.2);
			padding: 12rpx 20rpx;
			border-radius: 30rpx;
			
			.status-dot-large {
				width: 14rpx;
				height: 14rpx;
				border-radius: 50%;
				background: #ccc;
				margin-right: 10rpx;
				animation: pulse 2s infinite;
				
				&.active {
					background: #4CAF50;
				}
			}
			
			.status-text {
				font-size: 24rpx;
				color: #fff;
				font-weight: 500;
			}
		}
	}

	/* 内容区域 */
	.content {
		height: calc(100vh - 160rpx);
		width: 100%;
		background: #f5f7fa;
		border-radius: 32rpx 32rpx 0 0;
		padding: 25rpx;
		box-sizing: border-box;
		margin: 0;
	}

	/* 数据概览卡片 */
	.overview-card {
		background: #fff;
		border-radius: 20rpx;
		padding: 22rpx;
		box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.06);
		
		.overview-header {
			display: flex;
			align-items: center;
			margin-bottom: 20rpx;
			
			.overview-title {
				font-size: 30rpx;
				font-weight: 600;
				color: #1a1a1a;
			}
			
			.status-dot {
				width: 14rpx;
				height: 14rpx;
				border-radius: 50%;
				background: #ccc;
				margin-left: 12rpx;
				animation: pulse 2s infinite;
				
				&.active {
					background: #4CAF50;
				}
			}
		}
		
		.overview-grid {
			display: flex;
			flex-wrap: wrap;
			justify-content: space-between;
			align-items: stretch;
			gap: 14rpx;
			box-sizing: border-box;
		}
	}

	/* 概览项 */
	.overview-item {
		flex: 1 1 calc(50% - 7rpx);
		min-height: 170rpx;
		background: linear-gradient(135deg, #f8f9fa 0%, #e9ecef 100%);
		border-radius: 16rpx;
		padding: 24rpx 20rpx;
		display: flex;
		flex-direction: row;
		align-items: center;
		justify-content: flex-start;
		transition: transform 0.3s ease, box-shadow 0.3s ease;
		box-sizing: border-box;
		
		&:active {
			transform: scale(0.98);
			box-shadow: 0 4rpx 16rpx rgba(0, 0, 0, 0.1);
		}
		
		.item-icon {
			width: 72rpx;
			height: 72rpx;
			border-radius: 16rpx;
			display: flex;
			align-items: center;
			justify-content: center;
			flex-shrink: 0;
			
			image {
				width: 42rpx;
				height: 42rpx;
			}
			
			&.temp-icon {
				background: linear-gradient(135deg, #ff6b6b 0%, #ee5a5a 100%);
			}
			
			&.body-icon {
				background: linear-gradient(135deg, #4ecdc4 0%, #44a3a0 100%);
			}
			
			&.humi-icon {
				background: linear-gradient(135deg, #45b7d1 0%, #3a9fc8 100%);
			}
			
			&.smog-icon {
				background: linear-gradient(135deg, #96ceb4 0%, #85bb9e 100%);
			}
		}
		
		.item-info {
			flex: 1;
			display: flex;
			flex-direction: column;
			align-items: flex-start;
			margin-left: 20rpx;
			
			.item-value {
				font-size: 40rpx;
				font-weight: 700;
				color: #1a1a1a;
				
				.unit {
					font-size: 24rpx;
					font-weight: 400;
					color: #666;
					margin-left: 4rpx;
				}
			}
			
			.item-label {
				font-size: 24rpx;
				color: #999;
				margin-top: 4rpx;
			}
		}
	}

	/* 控制区域 */
	.control-section {
		margin-top: 20rpx;
		
		.section-header {
			margin-bottom: 16rpx;
			
			.section-title {
				font-size: 28rpx;
				font-weight: 600;
				color: #1a1a1a;
			}
		}
		
		.control-grid {
			display: flex;
			justify-content: space-between;
			gap: 14rpx;
		}
	}

	/* 控制卡片 */
	.control-card {
		flex: 1;
		background: #fff;
		border-radius: 20rpx;
		padding: 22rpx;
		box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.06);
		display: flex;
		flex-direction: column;
		align-items: center;
		transition: transform 0.3s ease, box-shadow 0.3s ease;
		
		&:active {
			transform: scale(0.98);
		}
		
		.control-header {
			display: flex;
			flex-direction: column;
			align-items: center;
			margin-bottom: 16rpx;
			
			.control-icon {
				width: 68rpx;
				height: 68rpx;
				border-radius: 16rpx;
				display: flex;
				align-items: center;
				justify-content: center;
				margin-bottom: 10rpx;
				
				image {
					width: 40rpx;
					height: 40rpx;
				}
				
				&.fan-icon {
					background: linear-gradient(135deg, #4CAF50 0%, #388e3c 100%);
				}
				
				&.beep-icon {
					background: linear-gradient(135deg, #FF9800 0%, #f57c00 100%);
				}
			}
			
			.control-name {
				font-size: 24rpx;
				color: #333;
				font-weight: 500;
			}
		}
		
		.control-body {
			display: flex;
			align-items: center;
			
			.control-switch {
				transform: scale(1.15);
			}
		}
	}

	/* 数据分析区域 */
	.analysis-section {
		margin-top: 18rpx;
		
		.section-header {
			margin-bottom: 16rpx;
			
			.section-title {
				font-size: 28rpx;
				font-weight: 600;
				color: #1a1a1a;
			}
		}
	}
	
	/* 数据分析卡片 */
	.analysis-card {
		background: #fff;
		border-radius: 20rpx;
		padding: 20rpx;
		box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.06);
		
		.analysis-grid {
			display: flex;
			flex-direction: column;
			gap: 12rpx;
		}
		
		.analysis-item {
			display: flex;
			align-items: center;
			padding: 16rpx;
			border-radius: 14rpx;
			background: #f8f9fa;
			transition: all 0.3s ease;
			
			&.level-good {
				background: linear-gradient(135deg, #e8f5e9 0%, #c8e6c9 100%);
				border-left: 6rpx solid #4CAF50;
			}
			
			&.level-warning {
				background: linear-gradient(135deg, #fff3e0 0%, #ffe0b2 100%);
				border-left: 6rpx solid #FF9800;
			}
			
			&.level-danger {
				background: linear-gradient(135deg, #ffebee 0%, #ffcdd2 100%);
				border-left: 6rpx solid #f44336;
			}
			
			&.level-default {
				background: #f5f5f5;
				border-left: 6rpx solid #9e9e9e;
			}
			
			.analysis-icon {
				font-size: 36rpx;
				margin-right: 16rpx;
			}
			
			.analysis-content {
				flex: 1;
				display: flex;
				flex-direction: column;
				
				.analysis-title {
					font-size: 24rpx;
					color: #666;
					margin-bottom: 4rpx;
				}
				
				.analysis-desc {
					font-size: 26rpx;
					color: #333;
					font-weight: 500;
				}
			}
			
			.analysis-arrow {
				font-size: 32rpx;
				color: #ccc;
				margin-left: 8rpx;
			}
		}
		
		.analysis-summary {
			display: flex;
			align-items: center;
			margin-top: 18rpx;
			padding-top: 18rpx;
			border-top: 2rpx solid #f0f0f0;
			
			.summary-icon {
				font-size: 48rpx;
				margin-right: 16rpx;
			}
			
			.summary-text {
				flex: 1;
				
				.summary-title {
					font-size: 30rpx;
					font-weight: 600;
					color: #1a1a1a;
					display: block;
					margin-bottom: 6rpx;
				}
				
				.summary-desc {
					font-size: 24rpx;
					color: #666;
				}
			}
		}
	}

	/* 滑动条区域 */
	.slider-section {
		margin-top: 18rpx;
		
		.section-header {
			margin-bottom: 16rpx;
			
			.section-title {
				font-size: 28rpx;
				font-weight: 600;
				color: #1a1a1a;
			}
		}
	}

	/* 滑动条卡片 */
	.slider-card {
		background: #fff;
		border-radius: 20rpx;
		padding: 22rpx;
		box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.06);
		margin-bottom: 14rpx;
		
		.slider-header {
			display: flex;
			justify-content: space-between;
			align-items: center;
			margin-bottom: 16rpx;
			
			.slider-label {
				font-size: 26rpx;
				color: #333;
				font-weight: 500;
			}
			
			.slider-value {
				font-size: 26rpx;
				color: #666;
				font-weight: 600;
			}
		}
		
		.slider-wrapper {
			padding: 0 6rpx;
		}
	}

	/* 底部安全距离 */
	.safe-bottom {
		height: 40rpx;
	}

	/* 脉冲动画 */
	@keyframes pulse {
		0%, 100% {
			opacity: 1;
			transform: scale(1);
		}
		50% {
			opacity: 0.6;
			transform: scale(1.1);
		}
	}
</style>
